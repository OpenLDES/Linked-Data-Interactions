package org.openldes.ldio.pipeline.creation;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.DatasetBridge;

import java.util.ArrayList;
import java.util.List;

/**
 * This LdioTransformer can be used for test purposes.
 */
public class LdioVaultTransformer extends LdioTransformer {
	private final List<Model> models;
	private final List<Dataset> datasets;

	public LdioVaultTransformer() {
		this.models = new ArrayList<>();
		this.datasets = new ArrayList<>();
	}

	@Override
	public void apply(Model model) {
		models.add(model);
		datasets.add(DatasetBridge.toDataset(model));
	}

	@Override
	public void applyDataset(Dataset dataset) {
		models.add(dataset.getDefaultModel());
		datasets.add(dataset);
	}

	public List<Model> getModels() {
		return models;
	}

	public List<Dataset> getDatasets() {
		return datasets;
	}
}
