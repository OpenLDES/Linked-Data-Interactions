package org.openldes.ldio.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.openldes.ldio.internal.InternalTestSupport.failingPipeline;
import static org.openldes.ldio.internal.InternalTestSupport.model;
import static org.openldes.ldio.internal.InternalTestSupport.pipeline;
import static org.openldes.ldio.pipeline.status.PipelineStatusTrigger.HALT;
import static org.openldes.ldio.pipeline.status.PipelineStatusTrigger.RESUME;

class LdioInternalInTest {
	private InternalPipelineRegistry registry;
	private InternalTestSupport.RecordingPipeline target;

	@BeforeEach
	void setUp() {
		registry = new InternalPipelineRegistry();
		target = pipeline("target", registry);
	}

	@Test
	void receive_processesModelInCallerThread() {
		target.in().receive(model("<http://example.org/x> <http://example.org/p> 1 ."));

		assertThat(target.received()).hasSize(1);
	}

	@Test
	void receive_blocksWhileHalted_untilResumed() {
		target.in().updateStatus(HALT);

		final CompletableFuture<Void> delivery = CompletableFuture.runAsync(() -> target.in().receive(model("")));

		await().during(Duration.ofMillis(300)).atMost(Duration.ofSeconds(2)).until(() -> !delivery.isDone());
		assertThat(target.received()).isEmpty();

		target.in().updateStatus(RESUME);

		await().atMost(Duration.ofSeconds(2)).until(delivery::isDone);
		assertThat(target.received()).hasSize(1);
	}

	@Test
	void receive_failsWhenDeletedWhileHalted() {
		target.in().updateStatus(HALT);
		final CompletableFuture<Void> delivery = CompletableFuture.runAsync(() -> target.in().receive(model("")));
		await().during(Duration.ofMillis(200)).atMost(Duration.ofSeconds(2)).until(() -> !delivery.isDone());

		target.in().shutdown();

		assertThatThrownBy(delivery::get)
				.isInstanceOf(ExecutionException.class)
				.hasCauseInstanceOf(InternalPipelineException.class);
		assertThat(target.received()).isEmpty();
		assertThat(registry.exists("target")).isFalse();
	}

	@Test
	void receive_propagatesErrorsOfTargetPipeline() {
		final LdioInternalIn failing = failingPipeline("failing", registry);

		assertThatThrownBy(() -> failing.receive(model(""))).hasMessage("boom");
	}
}
