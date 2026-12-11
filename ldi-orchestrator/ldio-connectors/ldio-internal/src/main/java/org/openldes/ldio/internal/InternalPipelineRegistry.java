package org.openldes.ldio.internal;

import org.apache.jena.rdf.model.Model;
import org.openldes.ldio.pipeline.creation.events.PipelineDeletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps pipeline names to the {@link LdioInternalIn} that starts them, and remembers which pipelines every
 * {@link LdioInternalOut} can deliver to, so loops between pipelines are detected at delivery time.
 * <p>
 * Delivery is synchronous: {@link #deliver(String, String, Model)} returns once the target pipeline has handled the
 * model, so the source pipeline (and e.g. its Kafka offset commit) only continues after that.
 */
@Component
public class InternalPipelineRegistry {
	private static final Logger log = LoggerFactory.getLogger(InternalPipelineRegistry.class);

	private final Map<String, LdioInternalIn> targets = new ConcurrentHashMap<>();
	private final Map<String, Set<String>> routes = new ConcurrentHashMap<>();
	/**
	 * Replaced (never cleared) after every change, so a result computed from an older state can't end up in it.
	 */
	private volatile Map<String, Boolean> loopCache = new ConcurrentHashMap<>();

	public void register(String pipeline, LdioInternalIn internalIn) {
		final LdioInternalIn existing = targets.putIfAbsent(pipeline, internalIn);
		if (existing != null && existing != internalIn) {
			throw new IllegalStateException("Pipeline '%s' is already registered as internal target".formatted(pipeline));
		}
		invalidateLoopCache();
		log.atDebug().log("Registered internal pipeline '{}'", pipeline);
	}

	public void unregister(String pipeline, LdioInternalIn internalIn) {
		if (targets.remove(pipeline, internalIn)) {
			invalidateLoopCache();
			log.atDebug().log("Unregistered internal pipeline '{}'", pipeline);
		}
	}

	public boolean exists(String pipeline) {
		return targets.containsKey(pipeline);
	}

	/**
	 * Records which pipelines the internal output of {@code source} can deliver to.
	 */
	public void registerRoutes(String source, Set<String> possibleTargets) {
		routes.put(source, Set.copyOf(possibleTargets));
		invalidateLoopCache();
	}

	@EventListener
	public void handlePipelineDeleted(PipelineDeletedEvent event) {
		routes.remove(event.pipelineId());
		final LdioInternalIn internalIn = targets.get(event.pipelineId());
		if (internalIn != null) {
			unregister(event.pipelineId(), internalIn);
		}
		invalidateLoopCache();
	}

	/**
	 * Hands a model to the pipeline {@code target} and returns once that pipeline has handled it.
	 *
	 * @throws InternalPipelineException when the target doesn't exist (anymore) or delivering would create a loop
	 */
	public void deliver(String source, String target, Model model) {
		if (createsLoop(source, target)) {
			throw InternalPipelineException.loop(source, target);
		}
		final LdioInternalIn internalIn = targets.get(target);
		if (internalIn == null) {
			throw InternalPipelineException.unavailable(target);
		}
		internalIn.receive(model);
	}

	/**
	 * A delivery from {@code source} to {@code target} creates a loop when {@code target} can, directly or through
	 * other internal pipelines, deliver back to {@code source}.
	 */
	boolean createsLoop(String source, String target) {
		if (source.equals(target)) {
			return true;
		}
		final Map<String, Boolean> cache = loopCache;
		return cache.computeIfAbsent(source + '\n' + target, key -> canReach(target, source));
	}

	private void invalidateLoopCache() {
		loopCache = new ConcurrentHashMap<>();
	}

	private boolean canReach(String from, String destination) {
		final Set<String> visited = new HashSet<>();
		final Deque<String> toVisit = new ArrayDeque<>();
		toVisit.add(from);
		while (!toVisit.isEmpty()) {
			final String current = toVisit.poll();
			if (!visited.add(current)) {
				continue;
			}
			final Set<String> currentRoutes = routes.get(current);
			if (currentRoutes == null) {
				continue;
			}
			if (currentRoutes.contains(destination)) {
				return true;
			}
			currentRoutes.stream()
					.filter(targets::containsKey)
					.filter(next -> !visited.contains(next))
					.forEach(toVisit::add);
		}
		return false;
	}
}
