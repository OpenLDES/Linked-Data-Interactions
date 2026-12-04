package org.openldes.ldi.types;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

import java.util.List;

/**
 * An {@link LdiOneToManyTransformer} that understands named graphs: the pipeline hands it every member as a
 * {@link Dataset}. A model passed to {@link #transform(Model)} is handled as a dataset with only a default graph,
 * and only the default graph of each result is returned.
 */
public interface LdiDatasetOneToManyTransformer extends LdiOneToManyTransformer {
	List<Dataset> transformDataset(Dataset dataset);

	@Override
	default List<Model> transform(Model model) {
		return transformDataset(DatasetBridge.toDataset(model)).stream()
				.map(dataset -> DatasetBridge.toModel(dataset, this))
				.toList();
	}
}
