package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.openldes.ldi.extractor.EmptyPropertyExtractor;
import org.openldes.ldi.extractor.PropertyExtractor;
import org.openldes.ldi.extractor.PropertyPathExtractor;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.ConfigPropertyMissingException;

import java.util.List;

import static org.openldes.ldio.LdioVersionObjectCreator.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Transforms a state object into a version object.",
		properties = {
				@LdioProperty(name = LdioVersionObjectCreatorConnector.DATE_OBSERVED,
						description = "Property path (IRI format '<>') that points to a literal which should be used as timestampPath. Defaults to current timestamp.",
						example = "\\<https://example.org/ObservedAt\\>",
						supportedValues = "[ARQ property path](https://jena.apache.org/documentation/query/property_paths.html)"),
				@LdioProperty(name = LdioVersionObjectCreatorConnector.MEMBER_TYPE, required = true, type = PropertyType.LIST,
						description = "Defines the RDF type(s) of the object to be transformed to a version object.",
						example = "https://example.org/Person",
						supportedValues = "One IRI or a list of IRIs"),
				@LdioProperty(name = LdioVersionObjectCreatorConnector.DELIMITER,
						description = "Defines how the version object id will be constructed. (versionOf + delimiter + dateObserved)",
						defaultValue = "/",
						example = "/"),
				@LdioProperty(name = LdioVersionObjectCreatorConnector.GENERATED_AT, type = PropertyType.URI,
						description = "A statement will be added to the model with the generatedAt value and the given property.",
						defaultValue = LdioVersionObjectCreatorConnector.DEFAULT_PROV_GENERATED_AT_TIME,
						example = LdioVersionObjectCreatorConnector.DEFAULT_PROV_GENERATED_AT_TIME),
				@LdioProperty(name = LdioVersionObjectCreatorConnector.VERSION_OF, type = PropertyType.URI,
						description = "A statement will be added to the model with the versionOf value and the given property.",
						defaultValue = LdioVersionObjectCreatorConnector.DEFAULT_VERSION_OF_KEY,
						example = LdioVersionObjectCreatorConnector.DEFAULT_VERSION_OF_KEY)
		})
public class LdioVersionObjectCreatorConnector implements LdioTransformerConfigurator {
	public static final String DATE_OBSERVED = "date-observed-property";
	public static final String MEMBER_TYPE = "member-type";
	public static final String DELIMITER = "delimiter";
	public static final String GENERATED_AT = "generatedAt-property";
	public static final String VERSION_OF = "versionOf-property";
	public static final String DEFAULT_PROV_GENERATED_AT_TIME = "http://www.w3.org/ns/prov#generatedAtTime";
	public static final String DEFAULT_VERSION_OF_KEY = "http://purl.org/dc/terms/isVersionOf";

	@Override
	public LdioTransformer configure(ComponentProperties properties) {
		Model initModel = ModelFactory.createDefaultModel();

		PropertyExtractor dateObservedPropertyExtractor = properties.getOptionalProperty(DATE_OBSERVED)
				.map(PropertyPathExtractor::from)
				.map(PropertyExtractor.class::cast)
				.orElseGet(EmptyPropertyExtractor::new);

		List<String> memberTypesPropertyList = properties.getPropertyList(MEMBER_TYPE);

		if (memberTypesPropertyList.isEmpty() || memberTypesPropertyList.stream().allMatch(String::isEmpty)) {
			throw new ConfigPropertyMissingException(properties.getPipelineName(), properties.getComponentName(), MEMBER_TYPE);
		}

		List<Resource> memberTypes = memberTypesPropertyList.stream()
				.map(initModel::createResource).toList();

		String delimiter = properties.getOptionalProperty(DELIMITER).orElse("/");

		Property generatedAtProperty = properties.getOptionalProperty(GENERATED_AT)
				.map(initModel::createProperty)
				.orElseGet(() -> initModel.createProperty(DEFAULT_PROV_GENERATED_AT_TIME));

		Property versionOfProperty = properties.getOptionalProperty(VERSION_OF)
				.map(initModel::createProperty)
				.orElseGet(() -> initModel.createProperty(DEFAULT_VERSION_OF_KEY));

		return new LdioVersionObjectCreator(dateObservedPropertyExtractor, memberTypes, delimiter,
				generatedAtProperty,
				versionOfProperty);
	}
}
