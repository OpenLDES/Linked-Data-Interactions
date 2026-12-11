package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Source pipeline → {@code Ldio:InternalOut} → several pipelines starting with {@code Ldio:InternalIn}, created
 * through the admin API like a real deployment. The source pipeline uses a test input that hands models to the
 * pipeline synchronously, like Kafka does, so the test can check that delivery finishes before the input continues.
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class InternalPipesIntegrationTest {
	private static final String CUSTOMER = "https://example.org/customer";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private ApplicationContext context;
	@Autowired
	private Recorder recorder;

	@Test
	void fanOut_withHaltAndDeleteOfTarget() throws Exception {
		createTarget("customer-acme");
		createTarget("members-public");
		createTarget("unrouted");
		createPipeline("""
				name: source
				input:
				  name: testIn
				outputs:
				  - name: recordingOut
				    config:
				      key: source
				  - name: Ldio:InternalOut
				    config:
				      pipeline: customer-acme
				      fallback-pipeline: unrouted
				  - name: Ldio:InternalOut
				    config:
				      pipeline: members-public
				""");
		final TestIn source = context.getBean("source", TestIn.class);

		// delivery is synchronous: once send() returns, the target pipelines have handled the model
		source.send(customer("acme"));
		assertThat(recorder.received("source")).hasSize(1);
		assertThat(recorder.received("customer-acme")).hasSize(1);
		assertThat(recorder.received("members-public")).hasSize(1);
		assertThat(recorder.received("customer-acme").getFirst())
				.isNotSameAs(recorder.received("members-public").getFirst());

		// a halted target blocks the source until it is resumed
		mockMvc.perform(post("/admin/api/v1/pipeline/customer-acme/halt")).andExpect(status().isOk());
		final CompletableFuture<Void> blocked = CompletableFuture.runAsync(() -> source.send(customer("acme")));
		await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5)).until(() -> !blocked.isDone());
		assertThat(recorder.received("customer-acme")).hasSize(1);

		mockMvc.perform(post("/admin/api/v1/pipeline/customer-acme/resume")).andExpect(status().isOk());
		blocked.get();
		assertThat(recorder.received("customer-acme")).hasSize(2);

		// a deleted target falls back to the fallback pipeline
		mockMvc.perform(delete("/admin/api/v1/pipeline/customer-acme")).andExpect(status().isAccepted());
		source.send(customer("acme"));
		assertThat(recorder.received("customer-acme")).hasSize(2);
		assertThat(recorder.received("unrouted")).hasSize(1);
		assertThat(recorder.received("members-public")).hasSize(3);
	}

	@Test
	void deletingAHaltedTarget_failsTheBlockedDelivery() throws Exception {
		createTarget("enrich");
		createPipeline("""
				name: source
				input:
				  name: testIn
				outputs:
				  - name: Ldio:InternalOut
				    config:
				      pipeline: enrich
				""");
		final TestIn source = context.getBean("source", TestIn.class);

		mockMvc.perform(post("/admin/api/v1/pipeline/enrich/halt")).andExpect(status().isOk());
		final CompletableFuture<Void> blocked = CompletableFuture.runAsync(() -> source.send(customer("acme")));
		await().during(Duration.ofMillis(300)).atMost(Duration.ofSeconds(5)).until(() -> !blocked.isDone());

		mockMvc.perform(delete("/admin/api/v1/pipeline/enrich")).andExpect(status().isAccepted());

		assertThatThrownBy(blocked::get).isInstanceOf(ExecutionException.class);
		assertThat(recorder.received("enrich")).isEmpty();
	}

	@Test
	void chainOfInternalPipelines() throws Exception {
		createTarget("publish");
		createPipeline("""
				name: enrich
				input:
				  name: Ldio:InternalIn
				outputs:
				  - name: Ldio:InternalOut
				    config:
				      pipeline: publish
				""");
		createPipeline("""
				name: source
				input:
				  name: testIn
				outputs:
				  - name: Ldio:InternalOut
				    config:
				      pipeline: enrich
				""");
		final TestIn source = context.getBean("source", TestIn.class);

		source.send(customer("acme"));

		assertThat(recorder.received("publish")).hasSize(1);
	}

	@Test
	void pipelineDeliveringToItself_isRejected() throws Exception {
		mockMvc.perform(post("/admin/api/v1/pipeline")
						.contentType("application/yaml")
						.content("""
								name: self
								input:
								  name: Ldio:InternalIn
								outputs:
								  - name: Ldio:InternalOut
								    config:
								      pipeline: self
								"""))
				.andExpect(status().is4xxClientError());
	}

	private void createTarget(String name) throws Exception {
		createPipeline("""
				name: %1$s
				input:
				  name: Ldio:InternalIn
				outputs:
				  - name: recordingOut
				    config:
				      key: %1$s
				""".formatted(name));
	}

	private void createPipeline(String yaml) throws Exception {
		mockMvc.perform(post("/admin/api/v1/pipeline").contentType("application/yaml").content(yaml))
				.andExpect(status().isCreated());
	}

	private static Model customer(String customer) {
		return model("<http://example.org/x> <%s> \"%s\" .".formatted(CUSTOMER, customer));
	}

	private static Model model(String turtle) {
		return RDFParser.fromString(turtle, Lang.TURTLE).toModel();
	}

	@TestConfiguration
	static class InternalPipesTestConfig {
		@Bean
		Recorder recorder() {
			return new Recorder();
		}

		@Bean("testIn")
		LdioInputConfigurator testIn() {
			return new LdioInputConfigurator() {
				@Override
				public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor,
				                           ApplicationEventPublisher eventPublisher, ComponentProperties properties) {
					final TestIn in = new TestIn(executor, properties.getPipelineName(), eventPublisher);
					in.start();
					return in;
				}

				@Override
				public boolean isAdapterRequired() {
					return false;
				}
			};
		}

		@Bean("recordingOut")
		LdioOutputConfigurator recordingOut(Recorder recorder) {
			return properties -> (LdiOutput) model -> recorder.record(properties.getProperty("key"), model);
		}
	}

	static class Recorder {
		private final Map<String, List<Model>> received = new ConcurrentHashMap<>();

		void record(String key, Model model) {
			received.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(model);
		}

		List<Model> received(String key) {
			return received.getOrDefault(key, List.of());
		}
	}

	static class TestIn extends LdioInput {
		TestIn(ComponentExecutor executor, String pipelineName, ApplicationEventPublisher eventPublisher) {
			super(executor, null, LdioObserver.register("testIn", pipelineName, null), eventPublisher);
		}

		void send(Model model) {
			processModel(model);
		}

		@Override
		public void shutdown() {
			// nothing to release
		}

		@Override
		protected void resume() {
			// not needed in this test
		}

		@Override
		protected void pause() {
			// not needed in this test
		}
	}
}
