package org.openldes.ldio.internal;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.jena.rdf.model.Model;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openldes.ldio.internal.config.LdioInternalOutAutoConfig.LdioInternalOutConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidConfigException;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openldes.ldio.internal.InternalTestSupport.failingPipeline;
import static org.openldes.ldio.internal.InternalTestSupport.model;
import static org.openldes.ldio.internal.InternalTestSupport.pipeline;
import static org.openldes.ldio.internal.LdioInternalOut.ROUTED_METRIC;
import static org.openldes.ldio.internal.LdioInternalOut.UNROUTED_METRIC;
import static org.openldes.ldio.pipeline.PipelineConfig.PIPELINE_NAME;

class LdioInternalOutTest {
	private static final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

	private InternalPipelineRegistry registry;
	private LdioInternalOutConfigurator configurator;
	private String source;

	@BeforeAll
	static void addMeterRegistry() {
		Metrics.addRegistry(meterRegistry);
	}

	@AfterAll
	static void removeMeterRegistry() {
		Metrics.removeRegistry(meterRegistry);
	}

	@BeforeEach
	void setUp() {
		registry = new InternalPipelineRegistry();
		configurator = new LdioInternalOutConfigurator(registry);
		source = "source-" + UUID.randomUUID();
	}

	@Test
	void target_receivesACopyOfEveryModel() {
		final var enrich = pipeline("enrich", registry);
		final Model model = model("<http://example.org/x> <http://example.org/p> 1 .");
		final LdioInternalOut out = out(Map.of("pipeline", "enrich"));

		out.accept(model);
		out.accept(model);

		assertThat(enrich.received()).hasSize(2);
		assertThat(enrich.received().getFirst()).isNotSameAs(model);
		assertThat(enrich.received().getFirst().isIsomorphicWith(model)).isTrue();
		assertThat(counter(ROUTED_METRIC)).isEqualTo(2);
	}

	@Test
	void missingTarget_goesToFallbackPipeline() {
		final var unrouted = pipeline("unrouted", registry);

		out(Map.of("pipeline", "enrich", "fallback-pipeline", "unrouted")).accept(model(""));

		assertThat(unrouted.received()).hasSize(1);
		assertThat(counter(ROUTED_METRIC)).isEqualTo(1);
	}

	@Test
	void targetCreatedLater_isUsed() {
		final var out = out(Map.of("pipeline", "enrich"));
		final var enrich = pipeline("enrich", registry);

		out.accept(model(""));

		assertThat(enrich.received()).hasSize(1);
	}

	@Test
	void withoutTargetOrFallback_modelIsDropped() {
		out(Map.of("pipeline", "enrich", "fallback-pipeline", "unrouted")).accept(model(""));

		assertThat(counter(UNROUTED_METRIC)).isEqualTo(1);
		assertThat(counter(ROUTED_METRIC)).isZero();
	}

	@Test
	void errorsInTargetPipeline_travelBackToSource() {
		failingPipeline("failing", registry);

		final LdioInternalOut out = out(Map.of("pipeline", "failing"));

		assertThatThrownBy(() -> out.accept(model(""))).hasMessage("boom");
		assertThat(counter(ROUTED_METRIC)).isZero();
	}

	@Test
	void loop_failsTheModel() {
		pipeline(source, registry);
		final var b = pipeline("b", registry);
		final LdioInternalOut out = out(Map.of("pipeline", "b"));
		configurator.configure(new ComponentProperties("b", LdioInternalOut.NAME, Map.of("pipeline", source)));

		assertThatThrownBy(() -> out.accept(model("")))
				.isInstanceOf(InternalPipelineException.class)
				.hasMessageContaining("loop");
		assertThat(b.received()).isEmpty();
	}

	@Test
	void invalidConfig_isRejected() {
		assertInvalid(Map.of(), "'pipeline' is required");
		assertInvalid(Map.of("pipeline", "a/b"), "not a valid pipeline name");
		assertInvalid(Map.of("pipeline", "a", "fallback-pipeline", "a/b"), "not a valid pipeline name");
		assertInvalid(Map.of("pipeline", source), "itself");
		assertInvalid(Map.of("pipeline", "a", "fallback-pipeline", source), "itself");
	}

	private void assertInvalid(Map<String, String> config, String message) {
		assertThatThrownBy(() -> out(config))
				.isInstanceOf(InvalidConfigException.class)
				.hasMessageContaining(message);
	}

	private LdioInternalOut out(Map<String, String> config) {
		return (LdioInternalOut) configurator.configure(new ComponentProperties(source, LdioInternalOut.NAME, config));
	}

	private double counter(String metric) {
		return meterRegistry.counter(metric, PIPELINE_NAME, source).count();
	}
}
