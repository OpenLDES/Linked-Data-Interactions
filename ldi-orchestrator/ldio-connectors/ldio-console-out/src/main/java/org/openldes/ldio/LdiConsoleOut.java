package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriter.getRdfWriter;

@SuppressWarnings("java:S2629")
public class LdiConsoleOut implements LdiDatasetOutput {
	public static final String NAME = "Ldio:ConsoleOut";
	private final Logger log = LoggerFactory.getLogger(LdiConsoleOut.class);
	private final LdiRdfWriter ldiRdfWriter;

	public LdiConsoleOut(LdiRdfWriterProperties properties) {
		ldiRdfWriter = getRdfWriter(properties);
	}

	@Override
	public void accept(Model model) {
		log.info(ldiRdfWriter.write(model));
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		log.info(ldiRdfWriter.writeDataset(dataset));
	}
}
