package org.openldes.ldio;

import org.openldes.ldi.VersionMaterialiser;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.query.Dataset;

public class LdioVersionMaterialiser extends LdioTransformer {
	public static final String NAME = "Ldio:VersionMaterialiser";
	private final VersionMaterialiser versionMaterialiser;

	public LdioVersionMaterialiser(Property versionOfProperty, boolean restrictToMembers) {
		this.versionMaterialiser = new VersionMaterialiser(versionOfProperty, restrictToMembers);
	}

	/**
	 * A version marked with the given delete property and object materialises to an empty set of triples.
	 */
	public LdioVersionMaterialiser(Property versionOfProperty, boolean restrictToMembers,
	                               Property versionDeleteProperty, RDFNode versionDeleteObject) {
		this.versionMaterialiser = new VersionMaterialiser(versionOfProperty, restrictToMembers,
				versionDeleteProperty, versionDeleteObject);
	}

	@Override
	public void apply(Model model) {
		this.next(versionMaterialiser.transform(model));
	}

	@Override
	public void applyDataset(Dataset dataset) {
		this.nextDataset(versionMaterialiser.transform(dataset));
	}
}
