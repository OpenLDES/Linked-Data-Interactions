package org.openldes.ldio;

import org.apache.jena.query.Query;
import org.apache.jena.query.QueryFactory;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioSparqlConstruct.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Transforms the model with a SPARQL CONSTRUCT query; each named graph in the result becomes a separate model.",
		properties = {
				@LdioProperty(name = LdioSparqlConstructConnector.QUERY, required = true,
						description = "Path to content of SPARQL Query/content of SPARQL query.",
						example = "query.rq",
						supportedValues = "Path/String"),
				@LdioProperty(name = LdioSparqlConstructConnector.INFER, type = PropertyType.BOOLEAN,
						description = "Include original model in end result.",
						defaultValue = "false",
						example = "false")
		})
public class LdioSparqlConstructConnector implements LdioTransformerConfigurator {
	public static final String QUERY = "query";
	public static final String INFER = "infer";

	@Override
	public LdioTransformer configure(ComponentProperties config) {
		String queryContents = config.getOptionalPropertyFromFile(QUERY).orElse(config.getProperty(QUERY));
		Query query = QueryFactory.create(queryContents);
		boolean inferMode = config.getOptionalBoolean(INFER).orElse(false);
		return new LdioSparqlConstruct(query, inferMode);
	}
}
