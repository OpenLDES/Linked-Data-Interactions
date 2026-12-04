package org.openldes.ldi.types;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

/**
 * An {@link LdiOutput} that understands named graphs: the pipeline hands it every member as a {@link Dataset}.
 * A model passed to {@link #accept(Model)} is handled as a dataset with only a default graph.
 */
public interface LdiDatasetOutput extends LdiOutput {
	void acceptDataset(Dataset dataset);

	@Override
	default void accept(Model model) {
		acceptDataset(DatasetBridge.toDataset(model));
	}
}
