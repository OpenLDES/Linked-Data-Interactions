package org.openldes.ldio;

import org.openldes.ldi.types.LdiDatasetOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

public class LdioNoopOut implements LdiDatasetOutput {
	public static final String NAME = "Ldio:NoopOut";

	@Override
	public void accept(Model linkedDataModel) {
		// No Operation
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		// No Operation
	}
}
