package org.openldes.ldi.types;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

import java.util.stream.Stream;

/**
 * An {@link LdiAdapter} that can produce named graphs: the pipeline asks it for {@link Dataset}s.
 * {@link #apply(Content)} returns only the default graph of each dataset.
 */
public interface LdiDatasetAdapter extends LdiAdapter {
	Stream<Dataset> applyDataset(Content content);

	@Override
	default Stream<Model> apply(Content content) {
		return applyDataset(content).map(dataset -> DatasetBridge.toModel(dataset, this));
	}
}
