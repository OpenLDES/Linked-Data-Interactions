package org.openldes.ldio.pipeline.creation;

import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiDatasetAdapter;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.pipeline.creation.model.ComponentExecutorImpl;
import org.openldes.ldio.pipeline.creation.model.LdiOutputLogger;
import org.openldes.ldio.pipeline.creation.model.LdioSender;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.openldes.ldio.pipeline.status.PipelineStatusTrigger.START;

/**
 * A member with named graphs travels from input to output through a pipeline that mixes components that understand
 * named graphs with components that only understand models.
 */
class NamedGraphPipelineTest {
	private static final String TRIG = """
			<http://ex/member> <http://ex/p> "default" .
			<http://ex/member> { <http://ex/member> <http://ex/q> "named" . }
			""";

	private final List<Dataset> datasetsOut = new ArrayList<>();
	private final List<Model> modelsOut = new ArrayList<>();
	private final LdiDatasetOutput datasetOutput = datasetsOut::add;
	private final LdiOutput modelOutput = modelsOut::add;

	@Test
	void namedGraphsReachDatasetOutputs_andModelOutputsReceiveTheDefaultGraph() {
		final TrigIn input = new TrigIn(executor(new DatasetAwareTransformer()), trigAdapter());

		input.send(TRIG);

		assertThat(datasetsOut).hasSize(1);
		final Dataset received = datasetsOut.getFirst();
		assertThat(received.getNamedModel("http://ex/member").size()).isEqualTo(1);
		assertThat(received.getDefaultModel().contains(null, ResourceFactory.createProperty("http://ex/marked"))).isTrue();
		assertThat(modelsOut).hasSize(1);
		assertThat(modelsOut.getFirst().size()).isEqualTo(2);
	}

	@Test
	void namedGraphsAreDroppedByAModelOnlyTransformer() {
		final TrigIn input = new TrigIn(executor(new ModelOnlyTransformer()), trigAdapter());

		input.send(TRIG);

		assertThat(datasetsOut).hasSize(1);
		assertThat(DatasetBridge.hasNamedGraphs(datasetsOut.getFirst())).isFalse();
		assertThat(datasetsOut.getFirst().getDefaultModel().size()).isEqualTo(1);
	}

	@Test
	void modelWithoutNamedGraphsReachesModelOutputsAsTheSameInstance() {
		final Model model = RDFParser.fromString("<http://ex/s> <http://ex/p> 1 .", Lang.TURTLE).toModel();
		final LdiAdapter modelAdapter = content -> Stream.of(model);
		final TrigIn input = new TrigIn(executor(new ModelOnlyTransformer(), new DatasetAwareTransformer()), modelAdapter);

		input.send("ignored");

		assertThat(modelsOut).containsExactly(model);
		assertThat(datasetsOut.getFirst().getDefaultModel()).isSameAs(model);
	}

	private ComponentExecutor executor(LdioTransformer... transformers) {
		final List<LdioTransformer> chain = new ArrayList<>(List.of(transformers));
		chain.add(new LdioSender("named-graph-test", List.of(
				new LdiOutputLogger(datasetOutput, ObservationRegistry.NOOP),
				new LdiOutputLogger(modelOutput, ObservationRegistry.NOOP))));
		return new ComponentExecutorImpl(LdioTransformer.link(chain.getFirst(), chain.subList(1, chain.size())));
	}

	private static LdiDatasetAdapter trigAdapter() {
		return content -> Stream.of(RDFParser.fromString(content.content(), Lang.TRIG).toDataset());
	}

	private static class DatasetAwareTransformer extends LdioTransformer {
		@Override
		public void apply(Model model) {
			applyDataset(DatasetBridge.toDataset(model));
		}

		@Override
		public void applyDataset(Dataset dataset) {
			dataset.getDefaultModel().add(ResourceFactory.createResource("http://ex/member"),
					ResourceFactory.createProperty("http://ex/marked"), "true");
			nextDataset(dataset);
		}
	}

	private static class ModelOnlyTransformer extends LdioTransformer {
		@Override
		public void apply(Model model) {
			next(model);
		}
	}

	private static class TrigIn extends LdioInput {
		TrigIn(ComponentExecutor executor, LdiAdapter adapter) {
			super(executor, adapter, LdioObserver.register("TrigIn", "named-graph-test", null),
					mock(ApplicationEventPublisher.class));
			updateStatus(START);
		}

		void send(String content) {
			processInput(content, Lang.TRIG.getHeaderString());
		}

		@Override
		public void shutdown() {
			// not needed in this test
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
