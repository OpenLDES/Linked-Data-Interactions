package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.connector.groups.RdfWriterPropertyGroup;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.HttpRequesterPropertyGroup;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties.RDF_WRITER;
import static org.openldes.ldio.LdioHttpOut.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Sends the model to a target url with an HTTP request.",
		properties = {
				@LdioProperty(name = LdioHttpOutConnector.ENDPOINT, required = true,
						description = "Target url",
						example = "http://example.com/endpoint",
						supportedValues = "HTTP and HTTPS urls"),
				@LdioProperty(name = LdioHttpOutConnector.CONTINUE_ON_FAIL, type = PropertyType.BOOLEAN,
						description = "Indicates if the pipeline continues when the target still answers with a non-2xx status after the retries",
						defaultValue = "true",
						example = "false")
		},
		propertyGroups = {RdfWriterPropertyGroup.class, HttpRequesterPropertyGroup.class})
public class LdioHttpOutConnector implements LdioOutputConfigurator {
	public static final String ENDPOINT = "endpoint";
	public static final String CONTINUE_ON_FAIL = "continueOnFail";

	@Override
	public LdiComponent configure(ComponentProperties config) {
		final RequestExecutor requestExecutor = new LdioRequestExecutorSupplier().getRequestExecutor(config);

		String targetURL = config.getProperty(ENDPOINT);
		boolean continueOnFail = config.getOptionalBoolean(CONTINUE_ON_FAIL).orElse(true);

		return new LdioHttpOut(requestExecutor, targetURL,
				new LdiRdfWriterProperties(config.extractNestedProperties(RDF_WRITER).getConfig()),
				continueOnFail);
	}
}
