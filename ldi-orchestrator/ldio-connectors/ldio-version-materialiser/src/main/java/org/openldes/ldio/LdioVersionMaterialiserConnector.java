package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioVersionMaterialiser.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Transforms a version object into a state object.",
		properties = {
				@LdioProperty(name = LdioVersionMaterialiserConnector.VERSION_OF, type = PropertyType.URI,
						description = "Property that points to the versionOfPath.",
						defaultValue = LdioVersionMaterialiserConnector.DEFAULT_VERSION_OF,
						example = "http://purl.org/dc/terms/isVersionOf"),
				@LdioProperty(name = LdioVersionMaterialiserConnector.RESTRICT_TO_MEMBERS, type = PropertyType.BOOLEAN,
						description = "Only returns the statements of the node containing the versionOf property, including potential nested blank nodes.",
						defaultValue = "false",
						example = "false")
		})
public class LdioVersionMaterialiserConnector implements LdioTransformerConfigurator {
	public static final String VERSION_OF = "versionOf-property";
	public static final String RESTRICT_TO_MEMBERS = "restrict-to-members";
	public static final String DEFAULT_VERSION_OF = "http://purl.org/dc/terms/isVersionOf";

	@Override
	public LdioTransformer configure(ComponentProperties config) {
		Model initModel = ModelFactory.createDefaultModel();

		Property versionOfProperty = config.getOptionalProperty(VERSION_OF)
				.map(initModel::createProperty)
				.orElse(initModel.createProperty(DEFAULT_VERSION_OF));
		boolean restrictToMembers = config.getOptionalBoolean(RESTRICT_TO_MEMBERS).orElse(false);

		return new LdioVersionMaterialiser(versionOfProperty, restrictToMembers);
	}
}
