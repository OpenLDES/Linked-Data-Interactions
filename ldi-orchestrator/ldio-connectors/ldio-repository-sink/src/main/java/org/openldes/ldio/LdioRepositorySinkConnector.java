package org.openldes.ldio;

import org.openldes.ldi.RepositorySink;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.status.LdioPipelineEventsListener;

import static org.openldes.ldio.LdioRepositorySink.NAME;
import static org.openldes.ldio.config.LdioRepositoryMaterialiserProperties.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Writes members in batches to a triplestore that supports the RDF4J remote repository API.",
		properties = {
				@LdioProperty(name = SPARQL_HOST, required = true,
						description = "The url of the server hosting the repository",
						example = "http://repositoryServer",
						supportedValues = "URL"),
				@LdioProperty(name = REPOSITORY_ID, required = true,
						description = "The rdf4j repository id",
						example = "repoId"),
				@LdioProperty(name = NAMED_GRAPH,
						description = "If set, the triples will be written to this named graph",
						example = "http://name",
						supportedValues = "Any valid IRI"),
				@LdioProperty(name = BATCH_SIZE, type = PropertyType.INTEGER,
						description = "Number of members or models that will be committed at once",
						defaultValue = "" + BATCH_SIZE_DEFAULT,
						example = "500"),
				@LdioProperty(name = BATCH_TIMEOUT, type = PropertyType.INTEGER,
						description = "If the batch size has not been reached within this number of milliseconds, the members will be committed anyway",
						defaultValue = "" + BATCH_TIMEOUT_DEFAULT,
						example = "30000")
		})
public class LdioRepositorySinkConnector implements LdioOutputConfigurator {
	private final LdioPipelineEventsListener<LdioRepositorySink> pipelineEventsListener;

	public LdioRepositorySinkConnector(LdioPipelineEventsListener<LdioRepositorySink> pipelineEventsListener) {
		this.pipelineEventsListener = pipelineEventsListener;
	}

	@Override
	public LdiComponent configure(ComponentProperties config) {
		final String hostUrl = config.getProperty(SPARQL_HOST);
		final String repositoryId = config.getProperty(REPOSITORY_ID);
		final String namedGraph = config.getOptionalProperty(NAMED_GRAPH).orElse("");
		final RepositorySink repositorySink = new RepositorySink(hostUrl, repositoryId, namedGraph);
		final int batchSize = config.getOptionalInteger(BATCH_SIZE).orElse(BATCH_SIZE_DEFAULT);
		final int batchTimeout = config.getOptionalInteger(BATCH_TIMEOUT).orElse(BATCH_TIMEOUT_DEFAULT);
		final LdioRepositorySink ldioRepositorySink = new LdioRepositorySink(repositorySink, batchSize, batchTimeout);
		pipelineEventsListener.registerComponent(config.getPipelineName(), ldioRepositorySink);
		return ldioRepositorySink;
	}
}
