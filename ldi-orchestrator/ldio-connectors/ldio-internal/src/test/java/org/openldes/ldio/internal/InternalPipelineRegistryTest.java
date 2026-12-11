package org.openldes.ldio.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openldes.ldio.pipeline.creation.events.PipelineDeletedEvent;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openldes.ldio.internal.InternalTestSupport.model;
import static org.openldes.ldio.internal.InternalTestSupport.pipeline;

class InternalPipelineRegistryTest {
	private InternalPipelineRegistry registry;

	@BeforeEach
	void setUp() {
		registry = new InternalPipelineRegistry();
	}

	@Test
	void deliver_handsModelToRegisteredPipeline() {
		final var target = pipeline("b", registry);

		registry.deliver("a", "b", model("<http://example.org/x> <http://example.org/p> 1 ."));

		assertThat(target.received()).hasSize(1);
	}

	@Test
	void deliver_failsForUnknownPipeline() {
		assertThatThrownBy(() -> registry.deliver("a", "b", model("")))
				.isInstanceOf(InternalPipelineException.class)
				.hasMessageContaining("'b' is not available");
	}

	@Test
	void register_twiceWithAnotherInputFails() {
		pipeline("b", registry);

		assertThatThrownBy(() -> pipeline("b", registry)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void shutdown_unregistersPipeline() {
		final var target = pipeline("b", registry);

		target.in().shutdown();

		assertThat(registry.exists("b")).isFalse();
	}

	@Test
	void deliveringToItself_isALoop() {
		pipeline("a", registry);

		assertThatThrownBy(() -> registry.deliver("a", "a", model("")))
				.isInstanceOf(InternalPipelineException.class)
				.hasMessageContaining("loop");
	}

	@Test
	void loopThroughOtherPipelines_isDetected() {
		pipeline("a", registry);
		final var b = pipeline("b", registry);
		pipeline("c", registry);
		registry.registerRoutes("a", Set.of("b"));
		registry.registerRoutes("b", Set.of("c"));
		registry.registerRoutes("c", Set.of("a"));

		assertThatThrownBy(() -> registry.deliver("a", "b", model("")))
				.isInstanceOf(InternalPipelineException.class)
				.hasMessageContaining("loop");
		assertThat(b.received()).isEmpty();
	}

	@Test
	void routeThroughPipelineWithoutInternalIn_isNoLoop() {
		pipeline("b", registry);
		// "kafka-source" has an InternalOut to "a" but doesn't start with InternalIn, so "b" can't reach it
		registry.registerRoutes("b", Set.of("kafka-source"));
		registry.registerRoutes("kafka-source", Set.of("a"));

		assertThat(registry.createsLoop("a", "b")).isFalse();
	}

	@Test
	void chainWithoutLoop_isAllowed() {
		pipeline("b", registry);
		final var c = pipeline("c", registry);
		registry.registerRoutes("a", Set.of("b"));
		registry.registerRoutes("b", Set.of("c"));

		registry.deliver("b", "c", model(""));

		assertThat(registry.createsLoop("a", "b")).isFalse();
		assertThat(c.received()).hasSize(1);
	}

	@Test
	void deletedPipeline_isForgotten() {
		pipeline("a", registry);
		pipeline("b", registry);
		registry.registerRoutes("a", Set.of("b"));
		registry.registerRoutes("b", Set.of("a"));
		assertThat(registry.createsLoop("a", "b")).isTrue();

		registry.handlePipelineDeleted(new PipelineDeletedEvent("b"));
		pipeline("b", registry);

		assertThat(registry.createsLoop("a", "b")).isFalse();
	}
}
