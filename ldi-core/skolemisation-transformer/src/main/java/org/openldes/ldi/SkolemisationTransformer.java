package org.openldes.ldi;

import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOneToOneTransformer;
import org.openldes.ldi.valueobjects.SkolemizedDataset;
import org.openldes.ldi.valueobjects.SkolemizedModel;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;

public class SkolemisationTransformer implements LdiDatasetOneToOneTransformer {
	public static final String SKOLEM_URI = "/.well-known/genid/";
	private final String skolemUriTemplate;

	public SkolemisationTransformer(String skolemDomain) {
		this.skolemUriTemplate = skolemDomain + SKOLEM_URI + "%s";
	}

	@Override
	public Model transform(Model model) {
		return new SkolemizedModel(skolemUriTemplate, model).getModel();
	}

	/**
	 * Skolemises the blank nodes in every graph, including blank nodes that name a graph. A blank node that occurs in
	 * several graphs gets the same skolem IRI in each of them.
	 */
	@Override
	public Dataset transformDataset(Dataset dataset) {
		if (!DatasetBridge.hasNamedGraphs(dataset)) {
			return DatasetBridge.toDataset(transform(dataset.getDefaultModel()));
		}
		return new SkolemizedDataset(skolemUriTemplate, dataset).getDataset();
	}
}
