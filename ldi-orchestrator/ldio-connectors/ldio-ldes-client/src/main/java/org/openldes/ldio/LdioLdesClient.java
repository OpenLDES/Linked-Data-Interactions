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

	private final Logger log = LoggerFactory.getLogger(LdioLdesClient.class);

	private final Supplier<MemberSupplier> memberSupplierProvider;
	private MemberSupplier memberSupplier;
	private final Duration retryInterval;
	private final boolean retriesEnabled;
	private final Object retryMonitor = new Object();
	private volatile boolean threadRunning = true;
	private final Supplier<Boolean> canGracefullyShutdownChecker;
	private volatile boolean paused = false;
	private final boolean keepState;
	private final String pipelineName;
	private final ClientStatusConsumer clientStatusConsumer;

	public LdioLdesClient(ComponentExecutor componentExecutor,
	                      LdioObserver ldioObserver,
	                      MemberSupplier memberSupplier,
	                      ApplicationEventPublisher applicationEventPublisher,
	                      boolean keepState, ClientStatusConsumer clientStatusConsumer) {
		this(componentExecutor, ldioObserver, () -> memberSupplier, applicationEventPublisher, keepState, clientStatusConsumer,
				Duration.ofSeconds(LdioLdesClientProperties.DEFAULT_RETRY_INTERVAL_SECONDS), true);
	}

	public LdioLdesClient(ComponentExecutor componentExecutor,
	                      LdioObserver ldioObserver,
	                      Supplier<MemberSupplier> memberSupplierProvider,
	                      ApplicationEventPublisher applicationEventPublisher,
	                      boolean keepState, ClientStatusConsumer clientStatusConsumer,
	                      Duration retryInterval, boolean retriesEnabled) {
		super(componentExecutor, null, ldioObserver, applicationEventPublisher);
		this.pipelineName = ldioObserver.getPipelineName();
		this.canGracefullyShutdownChecker = ldioObserver::hasProcessedAllData;
		this.memberSupplierProvider = memberSupplierProvider;
		this.retryInterval = retryInterval;
		this.retriesEnabled = retriesEnabled;
		this.keepState = keepState;
		this.clientStatusConsumer = clientStatusConsumer;
	}

	@Override
	public void start() {
		super.start();
		final ExecutorService executorService = newSingleThreadExecutor();
		executorService.submit(() -> {
			try {
				initMemberSupplier();
				this.run();
			} catch (RuntimeException e) {
				log.atWarn().log("HALTING pipeline because of an unhandled error");
				log.atError().log(e.getMessage());
				shutdownPipeline();
				throw e;
			}
		});
	}

	/**
	 * Builds the member supplier and initialises it. A source that is unavailable does not stop the pipeline:
	 * the client reports ERROR and retries every retryInterval until the source answers or the pipeline is stopped.
	 */
	private void initMemberSupplier() {
		while (threadRunning) {
			try {
				memberSupplier = memberSupplierProvider.get();
				memberSupplier.init();
				return;
			} catch (HttpRequestException e) {
				if (!retriesEnabled) {
					throw e;
				}
				clientStatusConsumer.accept(ClientStatus.ERROR);
				log.error("LDES source unavailable at start, retrying in {} seconds: {}", retryInterval.toSeconds(), e.getMessage());
				if (!sleepBeforeRetry()) {
					return;
				}
			}
		}
	}

	/**
	 * Halts the pipeline and waits retryInterval, after which the client resumes the pipeline itself. Resuming the
	 * pipeline through the pipeline resume endpoint ends the wait early.
	 *
	 * @return false when the pipeline was stopped while waiting
	 */
	private boolean sleepBeforeRetry() {
		updateStatus(PipelineStatusTrigger.HALT, StatusChangeSource.AUTO);
		synchronized (retryMonitor) {
			try {
				if (paused && threadRunning) {
					retryMonitor.wait(retryInterval.toMillis());
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		if (paused && threadRunning) {
			updateStatus(PipelineStatusTrigger.RESUME, StatusChangeSource.AUTO);
		}
		return threadRunning;
	}

	private void wakeUpRetryWait() {
		synchronized (retryMonitor) {
			retryMonitor.notifyAll();
		}
	}

	/**
	 * Fetches and processes the next member. On a source error the client reports ERROR, halts the pipeline, and
	 * resumes it after retryInterval or as soon as it is resumed manually.
	 */
	private void fetchAndProcessNextMember() {
		try {
			processModel(memberSupplier.get().getModel());
		} catch (HttpRequestException e) {
			if (!retriesEnabled) {
				throw e;
			}
			clientStatusConsumer.accept(ClientStatus.ERROR);
			log.error("LDES source unavailable, retrying in {} seconds: {}", retryInterval.toSeconds(), e.getMessage());
			if (!sleepBeforeRetry()) {
				threadRunning = false;
			}
		}
	}

	private void run() {
		try {
			while (threadRunning) {
				checkPause();
				fetchAndProcessNextMember();
			}
		} catch (EndOfLdesException e) {
			log.info("SHUTTING DOWN pipeline {} because end of LDES has been reached", pipelineName);
			shutdownPipeline();
		} catch (Exception e) {
			updateStatus(PipelineStatusTrigger.HALT, StatusChangeSource.AUTO);
			clientStatusConsumer.accept(ClientStatus.ERROR);
			log.error("LdesClientRunner FAILURE: {}", e.getMessage());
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
		if (!keepState && memberSupplier != null) {
			memberSupplier.destroyState();
		}
	}

	@Override
	protected void resume() {
		synchronized (this) {
			this.paused = false;
			this.notifyAll();
		}
		wakeUpRetryWait();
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
		wakeUpRetryWait();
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
