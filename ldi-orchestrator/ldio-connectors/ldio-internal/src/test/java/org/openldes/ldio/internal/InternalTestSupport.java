package org.openldes.ldio.internal;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.mockito.Mockito.mock;

final class InternalTestSupport {
	private InternalTestSupport() {
	}

	static Model model(String turtle) {
		return RDFParser.fromString(turtle, Lang.TURTLE).toModel();
	}

	/**
	 * A started {@link LdioInternalIn}, registered under its pipeline name, that records what it receives.
	 */
	static RecordingPipeline pipeline(String name, InternalPipelineRegistry registry) {
		final RecordingExecutor executor = new RecordingExecutor();
		final LdioInternalIn in = new LdioInternalIn(name, executor, LdioObserver.register(LdioInternalIn.NAME, name, null),
				mock(ApplicationEventPublisher.class), registry);
		registry.register(name, in);
		in.start();
		return new RecordingPipeline(in, executor.received);
	}

	/**
	 * A started, registered {@link LdioInternalIn} whose pipeline throws "boom" for every model.
	 */
	static LdioInternalIn failingPipeline(String name, InternalPipelineRegistry registry) {
		final LdioInternalIn in = new LdioInternalIn(name, model -> {
			throw new IllegalStateException("boom");
		}, LdioObserver.register(LdioInternalIn.NAME, name, null), mock(ApplicationEventPublisher.class), registry);
		registry.register(name, in);
		in.start();
		return in;
	}

	record RecordingPipeline(LdioInternalIn in, List<Model> received) {
	}

	static class RecordingExecutor implements ComponentExecutor {
		final List<Model> received = new CopyOnWriteArrayList<>();

		@Override
		public void transformLinkedData(Model linkedDataModel) {
			received.add(linkedDataModel);
		}
	}
}
