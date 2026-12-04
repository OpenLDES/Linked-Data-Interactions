package org.openldes.ldi.skolemisation;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

@FunctionalInterface
public interface Skolemizer {
	Model skolemize(Model model);

	/**
	 * Skolemises every graph of the dataset. By default, the dataset is left as is.
	 */
	default Dataset skolemizeDataset(Dataset dataset) {
		return dataset;
	}
}
