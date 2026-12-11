package org.openldes.ldio.internal;

import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Input of a pipeline that receives models from {@link LdioInternalOut} in other pipelines.
 * <p>
 * Models are processed in the caller's thread. While the pipeline is halted, {@link #receive(Model)} blocks until the
 * pipeline is resumed, so the source pipeline stops as well (with Kafka: it stops consuming). When the pipeline is
 * deleted, waiting callers fail with an {@link InternalPipelineException}.
 */
public class LdioInternalIn extends LdioInput {
	public static final String NAME = "Ldio:InternalIn";

	private final String pipelineName;
	private final InternalPipelineRegistry registry;
	private final Object lock = new Object();
	private boolean paused;
	private boolean shutdown;

	public LdioInternalIn(String pipelineName, ComponentExecutor executor, LdioObserver ldioObserver,
	                      ApplicationEventPublisher applicationEventPublisher, InternalPipelineRegistry registry) {
		super(executor, null, ldioObserver, applicationEventPublisher);
		this.pipelineName = pipelineName;
		this.registry = registry;
	}

	public void receive(Model model) {
		awaitRunning();
		processModel(model);
	}

	private void awaitRunning() {
		synchronized (lock) {
			while (paused && !shutdown) {
				try {
					lock.wait();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw InternalPipelineException.interrupted(pipelineName);
				}
			}
			if (shutdown) {
				throw InternalPipelineException.unavailable(pipelineName);
			}
		}
	}

	@Override
	protected void pause() {
		synchronized (lock) {
			paused = true;
		}
	}

	@Override
	protected void resume() {
		synchronized (lock) {
			paused = false;
			lock.notifyAll();
		}
	}

	@Override
	public void shutdown() {
		synchronized (lock) {
			shutdown = true;
			lock.notifyAll();
		}
		registry.unregister(pipelineName, this);
	}

}
