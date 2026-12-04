package org.openldes.ldi.types;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

/**
 * An {@link LdiOneToOneTransformer} that understands named graphs: the pipeline hands it every member as a
 * {@link Dataset}. A model passed to {@link #transform(Model)} is handled as a dataset with only a default graph,
 * and only the default graph of the result is returned.
 */
public interface LdiDatasetOneToOneTransformer extends LdiOneToOneTransformer {
	Dataset transformDataset(Dataset dataset);

	@Override
	default Model transform(Model model) {
		return DatasetBridge.toModel(transformDataset(DatasetBridge.toDataset(model)), this);
	}
}
