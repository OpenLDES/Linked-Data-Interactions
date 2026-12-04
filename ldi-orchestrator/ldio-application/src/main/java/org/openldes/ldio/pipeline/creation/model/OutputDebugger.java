package org.openldes.ldio.pipeline.creation.model;

import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.openldes.ldi.types.LdiOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wrapper around any LdiOutput for debugging purposes
 */
public class OutputDebugger implements LdiDatasetOutput {
	private final Logger log;
	private final LdiOutput ldiOutput;

	public OutputDebugger(LdiOutput ldiOutput) {
		this.ldiOutput = ldiOutput;
		log = LoggerFactory.getLogger(ldiOutput.getClass());
	}

	@Override
	public void accept(Model model) {
		log.atDebug().log("Starting model: \n" + RDFWriter.source(model).lang(Lang.TTL).asString());
		ldiOutput.accept(model);
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		log.atDebug().log("Starting model: \n" + RDFWriter.source(dataset).lang(Lang.TRIG).asString());
		DatasetBridge.accept(ldiOutput, dataset);
	}
}
