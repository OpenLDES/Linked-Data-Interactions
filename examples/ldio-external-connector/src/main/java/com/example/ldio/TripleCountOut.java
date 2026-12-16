package com.example.ldio;

import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.LdiOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Example output: logs how many triples each model contains.
 */
public class TripleCountOut implements LdiOutput {
	public static final String NAME = "Example:TripleCountOut";
	private static final Logger log = LoggerFactory.getLogger(TripleCountOut.class);

	private final String label;

	public TripleCountOut(String label) {
		this.label = label;
	}

	@Override
	public void accept(Model model) {
		log.info("{} [{}] received model with {} triples", NAME, label, model.size());
	}
}
