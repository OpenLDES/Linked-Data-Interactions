package org.openldes.ldio.pipeline.creation;

import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.ObserveConfiguration;
import io.micrometer.observation.annotation.Observed;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Ldio Wrapper that will be used to wrap any
 * {@link org.openldes.ldi.types.LdiOneToOneTransformer} or
 * {@link org.openldes.ldi.types.LdiOneToManyTransformer}
 */
public abstract class LdioTransformer implements LdiComponent {
	private LdioTransformer nextProcessor;
	private final Logger log = LoggerFactory.getLogger(this.getClass());

	public abstract void apply(Model model);

	/**
	 * Receives a member that holds named graphs.
	 * <p>
	 * Transformers that understand named graphs override this method, and let {@link #apply(Model)} delegate to it
	 * with {@link DatasetBridge#toDataset(Model)}. By default, the transformer receives the default graph only,
	 * through {@link #apply(Model)}.
	 */
	public void applyDataset(Dataset dataset) {
		apply(DatasetBridge.toModel(dataset, this));
	}

	@Observed
	protected void next(Model model) {
		try {
			if (nextProcessor != null) {
				nextProcessor.apply(model);
			}
		} catch (Exception e) {
			log.atError().log(ObserveConfiguration.ERROR_TEMPLATE, "transformModel", e.getMessage());
			throw e;
		}
	}

	/**
	 * Passes a member that may hold named graphs on to the next transformer.
	 * <p>
	 * A member without named graphs is passed on through {@link #apply(Model)}, exactly as {@link #next(Model)}
	 * does; a member with named graphs through {@link #applyDataset(Dataset)}.
	 */
	@Observed
	protected void nextDataset(Dataset dataset) {
		try {
			if (nextProcessor != null) {
				if (DatasetBridge.hasNamedGraphs(dataset)) {
					nextProcessor.applyDataset(dataset);
				} else {
					nextProcessor.apply(dataset.getDefaultModel());
				}
			}
		} catch (Exception e) {
			log.atError().log(ObserveConfiguration.ERROR_TEMPLATE, "transformModel", e.getMessage());
			throw e;
		}
	}

	public static LdioTransformer link(LdioTransformer first, List<LdioTransformer> chain) {
		LdioTransformer head = first;
		for (LdioTransformer nextInChain : chain) {
			head.nextProcessor = nextInChain;
			head = nextInChain;
		}
		return first;
	}

}
