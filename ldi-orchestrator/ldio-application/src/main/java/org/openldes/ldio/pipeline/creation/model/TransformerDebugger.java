package org.openldes.ldio.pipeline.creation.model;

import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wrapper around any LdioTransformer for debugging purposes
 */
public class TransformerDebugger extends LdioTransformer {
	private final Logger log;

	public TransformerDebugger(LdioTransformer ldiTransformer) {
		log = LoggerFactory.getLogger(ldiTransformer.getClass());
	}

	@Override
	public void apply(Model model) {
		log.atDebug().log("Starting model: \n {}", RDFWriter.source(model).lang(Lang.TTL).asString());
		this.next(model);
	}

	@Override
	public void applyDataset(Dataset dataset) {
		log.atDebug().log("Starting model: \n {}", RDFWriter.source(dataset).lang(Lang.TRIG).asString());
		this.nextDataset(dataset);
	}
}
