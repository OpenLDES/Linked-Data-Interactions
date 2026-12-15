package org.openldes.ldio;

import org.openldes.ldi.requestexecutor.exceptions.HttpRequestException;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.management.status.ClientStatusConsumer;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.events.PipelineShutdownEvent;
import org.openldes.ldio.pipeline.status.PipelineStatusTrigger;
import org.openldes.ldio.pipeline.status.StatusChangeSource;
import ldes.client.treenodesupplier.domain.valueobject.ClientStatus;
import ldes.client.treenodesupplier.domain.valueobject.EndOfLdesException;
import ldes.client.treenodesupplier.membersuppliers.MemberSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;

import static java.util.concurrent.Executors.newSingleThreadExecutor;

public class LdioLdesClient extends LdioInput {

	public static final String NAME = "Ldio:LdesClient";
	public static final String LDIO_SHUTDOWN_THREAD_NAME = "ldio-ldes-client-shutdown";
	private static final Duration AWAIT_NEW_URLS_POLL_INTERVAL = Duration.ofSeconds(1);

	private final Logger log = LoggerFactory.getLogger(LdioLdesClient.class);

	private final MemberSupplier memberSupplier;
	private boolean threadRunning = true;
	private final Supplier<Boolean> canGracefullyShutdownChecker;
	private boolean paused = false;
	private final boolean keepState;
	private final String pipelineName;
	private final ClientStatusConsumer clientStatusConsumer;
	private final boolean awaitNewUrls;
	private boolean awaiting = false;

	public LdioLdesClient(ComponentExecutor componentExecutor,
	                      LdioObserver ldioObserver,
	                      MemberSupplier memberSupplier,
	                      ApplicationEventPublisher applicationEventPublisher,
	                      boolean keepState, ClientStatusConsumer clientStatusConsumer) {
		this(componentExecutor, ldioObserver, memberSupplier, applicationEventPublisher, keepState, clientStatusConsumer, false);
	}

	/**
	 * @param awaitNewUrls when <code>true</code>, the client waits for new urls instead of shutting down the pipeline
	 *                     when the end of the LDES is reached
	 */
	public LdioLdesClient(ComponentExecutor componentExecutor,
	                      LdioObserver ldioObserver,
	                      MemberSupplier memberSupplier,
	                      ApplicationEventPublisher applicationEventPublisher,
	                      boolean keepState, ClientStatusConsumer clientStatusConsumer,
	                      boolean awaitNewUrls) {
		super(componentExecutor, null, ldioObserver, applicationEventPublisher);
		this.pipelineName = ldioObserver.getPipelineName();
		this.canGracefullyShutdownChecker = ldioObserver::hasProcessedAllData;
		this.memberSupplier = memberSupplier;
		this.keepState = keepState;
		this.clientStatusConsumer = clientStatusConsumer;
		this.awaitNewUrls = awaitNewUrls;
	}

	@Override
	public void start() {
		super.start();
		final ExecutorService executorService = newSingleThreadExecutor();
		executorService.submit(() -> {
			try {
				memberSupplier.init();
				this.run();
			} catch (RuntimeException e) {
				log.atWarn().log("HALTING pipeline because of an unhandled error");
				log.atError().log(e.getMessage());
				shutdownPipeline();
				throw e;
			}
		});
	}

	private synchronized void run() {
		try {
			while (threadRunning) {
				checkPause();
				processNextMember();
			}
		} catch (EndOfLdesException e) {
			log.info("SHUTTING DOWN pipeline {} because end of LDES has been reached", pipelineName);
			shutdownPipeline();
		} catch (HttpRequestException e) {
			updateStatus(PipelineStatusTrigger.HALT, StatusChangeSource.AUTO);
			clientStatusConsumer.accept(ClientStatus.ERROR);
			log.error("LDES URL unavailable. Client paused: {}", e.getMessage());
			run();
		} catch (Exception e) {
			updateStatus(PipelineStatusTrigger.HALT, StatusChangeSource.AUTO);
			clientStatusConsumer.accept(ClientStatus.ERROR);
			log.error("LdesClientRunner FAILURE: {}", e.getMessage());
		}
	}

	private synchronized void processNextMember() throws InterruptedException {
		try {
			processModel(memberSupplier.get().getModel());
			awaiting = false;
		} catch (EndOfLdesException e) {
			if (!awaitNewUrls) {
				throw e;
			}
			if (!awaiting) {
				log.info("End of LDES reached for pipeline {}: waiting for new urls", pipelineName);
				awaiting = true;
			}
			// wait releases the monitor, so the pipeline can be paused and resumed meanwhile
			this.wait(AWAIT_NEW_URLS_POLL_INTERVAL.toMillis());
		}
	}

	private synchronized void checkPause() {
		while (paused) {
			try {
				this.wait();
			} catch (InterruptedException e) {
				log.error("Thread interrupted: {}", e.getMessage());
				Thread.currentThread().interrupt();
			}
		}
	}

	@Override
	public void shutdown() {
		shutdownPipeline();
		if (!keepState) {
			memberSupplier.destroyState();
		}
	}

	@Override
	protected synchronized void resume() {
		this.paused = false;
		this.notifyAll();
	}

	@Override
	protected void pause() {
		this.paused = true;
	}

	private void shutdownPipeline() {
		try {
			Thread.ofVirtual().start(this::shutdownPipelineThread).join();
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
	}

	private void shutdownPipelineThread() {
		threadRunning = false;
		do {
			try {
				Thread.sleep(Duration.ofSeconds(1));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		} while (Boolean.FALSE.equals(canGracefullyShutdownChecker.get()));
		updateStatus(PipelineStatusTrigger.HALT);
		applicationEventPublisher.publishEvent(new PipelineShutdownEvent(pipelineName));
	}
}
