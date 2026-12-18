package org.openldes.ldio;

import org.openldes.ldi.requestexecutor.exceptions.HttpRequestException;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.management.status.ClientStatusConsumer;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.events.PipelineShutdownEvent;
import org.openldes.ldio.pipeline.status.PipelineStatus;
import org.openldes.ldio.pipeline.status.PipelineStatusTrigger;
import org.openldes.ldio.pipeline.status.StatusChangeSource;
import org.openldes.ldio.pipeline.status.events.PipelineStatusEvent;
import ldes.client.treenodesupplier.domain.valueobject.ClientStatus;
import ldes.client.treenodesupplier.domain.valueobject.EndOfLdesException;
import ldes.client.treenodesupplier.membersuppliers.MemberSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;

import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LdioLdesClientTest {

	@Mock
	private ComponentExecutor componentExecutor;

	@Mock
	private LdioObserver observer;

	@Mock
	private MemberSupplier supplier;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	@Mock
	private ClientStatusConsumer clientStatusConsumer;

	private LdioLdesClient client;
	private final String pipelineName = "pipeline";

	@BeforeEach
	void setUp() {
		when(observer.getPipelineName()).thenReturn(pipelineName);
		client = new LdioLdesClient(
				componentExecutor,
				observer,
				supplier,
				eventPublisher,
				false,
				clientStatusConsumer);
	}

	@AfterEach
	void tearDown() {
		client.shutdown();
	}

	@Test
	void when_EndOfLdesException_And_AllDataProcessed_ShutdownPipeline() {
		when(observer.hasProcessedAllData()).thenReturn(false).thenReturn(true);
		when(supplier.get()).thenThrow(EndOfLdesException.class);

		client.start();

		await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> {
			verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.RUNNING, StatusChangeSource.MANUAL));
			verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.HALTED, StatusChangeSource.MANUAL));
			verify(eventPublisher).publishEvent(new PipelineShutdownEvent(pipelineName));
		});
	}

	@Test
	void when_RuntimeException_StopPipeline() {
		when(observer.hasProcessedAllData()).thenReturn(true);
		doThrow(RuntimeException.class).when(supplier).init();

		client.start();

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.RUNNING, StatusChangeSource.MANUAL));
            verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.HALTED, StatusChangeSource.MANUAL));
        });

	}

	@Test
	void when_SourceUnavailable_HaltPipeline_And_RetryWhenResumedManually() {
		when(observer.hasProcessedAllData()).thenReturn(true);
		when(supplier.get())
				.thenThrow(new HttpRequestException(new RuntimeException("source unavailable")))
				.thenThrow(EndOfLdesException.class);
		client = clientWithRetryInterval(Duration.ofSeconds(60));

		client.start();

		await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
				verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.HALTED, StatusChangeSource.AUTO)));
		verify(clientStatusConsumer).accept(ClientStatus.ERROR);

		client.updateStatus(PipelineStatusTrigger.RESUME);

		await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> verify(supplier, times(2)).get());
	}

	@Test
	void when_SourceUnavailable_HaltPipeline_And_ResumeAutomaticallyAfterRetryInterval() {
		when(observer.hasProcessedAllData()).thenReturn(true);
		when(supplier.get())
				.thenThrow(new HttpRequestException(new RuntimeException("source unavailable")))
				.thenThrow(EndOfLdesException.class);
		client = clientWithRetryInterval(Duration.ofSeconds(1));

		client.start();

		await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
			verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.HALTED, StatusChangeSource.AUTO));
			verify(eventPublisher).publishEvent(new PipelineStatusEvent(pipelineName, PipelineStatus.RUNNING, StatusChangeSource.AUTO));
			verify(supplier, times(2)).get();
		});
	}

	private LdioLdesClient clientWithRetryInterval(Duration retryInterval) {
		return new LdioLdesClient(componentExecutor, observer, () -> supplier, eventPublisher, false,
				clientStatusConsumer, retryInterval, true);
	}
}