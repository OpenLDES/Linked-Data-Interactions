package org.openldes.ldio;

import org.openldes.ldi.SparqlConstructTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.apache.jena.query.Dataset;
import org.apache.jena.query.Query;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.jena.rdf.model.Model;

public class LdioSparqlConstruct extends LdioTransformer {
	public static final String NAME = "Ldio:SparqlConstructTransformer";
	private final SparqlConstructTransformer transformer;

	public LdioSparqlConstruct(Query query, boolean inferMode) {
		this(query, inferMode, false);
	}

	public LdioSparqlConstruct(Query query, boolean inferMode, boolean keepNamedGraphs) {
		transformer = new SparqlConstructTransformer(query, inferMode, keepNamedGraphs);
	}

	@Override
	public void apply(Model model) {
		if (transformer.keepsNamedGraphs()) {
			applyDataset(DatasetBridge.toDataset(model));
		} else {
			transformer.transform(model).forEach(this::next);
		}
	}

	@Override
	public void applyDataset(Dataset dataset) {
		transformer.transformDataset(dataset).forEach(this::nextDataset);
	}
}
