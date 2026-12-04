package org.openldes.ldio.pipeline.creation.model;

import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.ObserveConfiguration;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wrapper around any LdiOutput for logging purposes
 */
public class LdiOutputLogger implements LdiDatasetOutput {
	private final LdiOutput ldiOutput;
	private final ObservationRegistry observationRegistry;
	private final Logger log;

	public LdiOutputLogger(LdiOutput ldiOutput, ObservationRegistry observationRegistry) {
		this.ldiOutput = ldiOutput;
		this.observationRegistry = observationRegistry;
		log = LoggerFactory.getLogger(ldiOutput.getClass());
	}

	@Override
	public void accept(Model model) {
		observe(() -> ldiOutput.accept(model));
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		observe(() -> DatasetBridge.accept(ldiOutput, dataset));
	}

	private void observe(Runnable output) {
		Observation.createNotStarted(this.getClass().getSimpleName(), observationRegistry)
				.contextualName("accept")
				.observe(() -> {
					try {
						output.run();
					} catch (Exception e) {
						log.atError().log(ObserveConfiguration.ERROR_TEMPLATE, "output", e.getMessage());
						throw e;
					}
				});
	}
}
