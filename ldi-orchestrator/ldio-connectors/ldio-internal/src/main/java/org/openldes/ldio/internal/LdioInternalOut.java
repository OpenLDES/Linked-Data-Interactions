package org.openldes.ldio.internal;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.openldes.ldi.types.LdiOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;

import static org.openldes.ldio.pipeline.PipelineConfig.PIPELINE_NAME;

/**
 * Output that hands every model to another pipeline in the same orchestrator, which starts with
 * {@link LdioInternalIn}.
 * <p>
 * Routing:
 * <ol>
 *     <li>the configured {@code pipeline};</li>
 *     <li>{@code fallback-pipeline} when that pipeline doesn't exist (yet);</li>
 *     <li>otherwise the model is dropped, a warning is logged and {@code ldio_internal_unrouted} is incremented.</li>
 * </ol>
 * The target gets its own copy of the model, because its transformers may change it while the other outputs of this
 * pipeline are still using it. Delivery is synchronous.
 */
public class LdioInternalOut implements LdiOutput {
	public static final String NAME = "Ldio:InternalOut";
	static final String ROUTED_METRIC = "ldio_internal_routed";
	static final String UNROUTED_METRIC = "ldio_internal_unrouted";

	private static final Logger log = LoggerFactory.getLogger(LdioInternalOut.class);

	private final String sourcePipeline;
	private final String targetPipeline;
	private final String fallbackPipeline;
	private final InternalPipelineRegistry registry;
	private final Counter routed;
	private final Counter unrouted;

	/**
	 * @param sourcePipeline  the pipeline this output belongs to
	 * @param targetPipeline  the pipeline that receives the models
	 * @param fallbackPipeline pipeline used when the target doesn't exist, may be {@code null}
	 */
	public LdioInternalOut(String sourcePipeline, String targetPipeline, String fallbackPipeline,
	                       InternalPipelineRegistry registry) {
		this.sourcePipeline = sourcePipeline;
		this.targetPipeline = targetPipeline;
		this.fallbackPipeline = fallbackPipeline;
		this.registry = registry;
		this.routed = Metrics.counter(ROUTED_METRIC, PIPELINE_NAME, sourcePipeline);
		this.unrouted = Metrics.counter(UNROUTED_METRIC, PIPELINE_NAME, sourcePipeline);
		registry.registerRoutes(sourcePipeline, possibleTargets());
	}

	@Override
	public void accept(Model model) {
		if (registry.exists(targetPipeline)) {
			deliver(targetPipeline, model);
		} else if (fallbackPipeline == null) {
			drop("Pipeline '{}': no internal pipeline '{}', model dropped", sourcePipeline, targetPipeline);
		} else if (registry.exists(fallbackPipeline)) {
			log.atInfo().log("Pipeline '{}': no internal pipeline '{}', model sent to fallback pipeline '{}'",
					sourcePipeline, targetPipeline, fallbackPipeline);
			deliver(fallbackPipeline, model);
		} else {
			drop("Pipeline '{}': neither internal pipeline '{}' nor fallback pipeline '{}' exists, model dropped",
					sourcePipeline, targetPipeline, fallbackPipeline);
		}
	}

	private void deliver(String destination, Model model) {
		registry.deliver(sourcePipeline, destination, copy(model));
		routed.increment();
	}

	private void drop(String message, Object... arguments) {
		unrouted.increment();
		log.atWarn().log(message, arguments);
	}

	private Set<String> possibleTargets() {
		final Set<String> targets = new HashSet<>();
		targets.add(targetPipeline);
		if (fallbackPipeline != null) {
			targets.add(fallbackPipeline);
		}
		return targets;
	}

	private static Model copy(Model model) {
		final Model copy = ModelFactory.createDefaultModel();
		copy.setNsPrefixes(model.getNsPrefixMap());
		return copy.add(model);
	}
}
