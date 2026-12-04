package org.openldes.ldi.services;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.DatasetBridge;

/**
 * The Component Executor build a pipeline for the Linked Data Interactions
 * Orchestrator.
 *
 * Each linked data model (RDF) passed on to the Component Executor will be
 * passed through all configured
 * LDI Transformers to finally be exported by all configured LDI Outputs
 */
public interface ComponentExecutor {
	/**
	 * Passes linked data model to the Linked Data Interactions Orchestrator
	 * pipeline
	 *
	 * @param linkedDataModel
	 *            A RDF Model to be transformed
	 */
	void transformLinkedData(Model linkedDataModel);

	/**
	 * Passes linked data, possibly including named graphs, to the pipeline.
	 * <p>
	 * Implementations that do not override this method receive the default graph only, through
	 * {@link #transformLinkedData(Model)}.
	 *
	 * @param dataset
	 *            An RDF dataset to be transformed
	 */
	default void transformDataset(Dataset dataset) {
		transformLinkedData(DatasetBridge.toModel(dataset, this));
	}
}
