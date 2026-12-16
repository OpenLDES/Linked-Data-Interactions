package org.openldes.ldio;

import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.config.PropertyPathExtractorConverter;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.HttpRequesterPropertyGroup;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;
import org.springframework.beans.factory.ListableBeanFactory;

import java.util.Map;

import static org.openldes.ldio.LdioHttpEnricher.NAME;
import static org.openldes.ldio.config.LdioHttpEnricherProperties.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Sends a GET or POST HTTP request to a dynamic URL provided by the model. The response is converted to linked data by an adapter and added to the incoming model.",
		properties = {
				@LdioProperty(name = ADAPTER_NAME, required = true,
						description = "This transformer requires an [ldio-adapter](../ldio-adapters) to convert the responses to linked data",
						example = "Ldio:RdfAdapter",
						supportedValues = "Names of the supported LDIO Adapters"),
				@LdioProperty(name = ADAPTER_CONFIG,
						description = "Config of the adapter, as nested properties (adapter.config.xxx)",
						example = "core-context: file:///ldio/jsonld/observation.jsonld",
						supportedValues = "The properties of the adapter"),
				@LdioProperty(name = URL_PROPERTY_PATH, required = true,
						description = "Path defining the url that needs to be selected on the model for the http request",
						example = "<http://example.org/url>",
						supportedValues = "Valid property paths"),
				@LdioProperty(name = HEADER_PROPERTY_PATH,
						description = "Path defining the headers that needs to be selected on the model for the http request",
						example = "<http://example.org/header>",
						supportedValues = "Valid property paths"),
				@LdioProperty(name = BODY_PROPERTY_PATH,
						description = "Path defining the body that needs to be selected on the model to be added when a POST http request is used",
						example = "<http://example.org/meta>/<http://example.org/body>",
						supportedValues = "Valid property paths"),
				@LdioProperty(name = HTTP_METHOD_PROPERTY_PATH,
						description = "Path defining the http method (GET or POST) that needs to be selected on the model for the http request. Without it, or without a value on the model, GET is used",
						example = "<http://example.org/meta>/<http://example.org/method>",
						supportedValues = "Valid property paths")
		},
		propertyGroups = HttpRequesterPropertyGroup.class)
public class LdioHttpEnricherConnector implements LdioTransformerConfigurator {
	private final ListableBeanFactory beanFactory;

	public LdioHttpEnricherConnector(ListableBeanFactory beanFactory) {
		this.beanFactory = beanFactory;
	}

	@Override
	public LdioTransformer configure(ComponentProperties config) {
		final LdiAdapter adapter = createAdapter(config);
		final RequestPropertyPathExtractors requestPropertyPaths = new PropertyPathExtractorConverter(config)
				.mapToPropertyPathExtractors();
		final RequestExecutor requestExecutor = new LdioRequestExecutorSupplier().getRequestExecutor(config);
		return new LdioHttpEnricher(adapter, requestExecutor, requestPropertyPaths);
	}

	private LdiAdapter createAdapter(ComponentProperties config) {
		final LdioAdapterConfigurator adapterConfigurator = findAdapterConfigurator(config.getProperty(ADAPTER_NAME));
		return (LdiAdapter) adapterConfigurator.configure(config.extractNestedProperties(ADAPTER_CONFIG));
	}

	/**
	 * Adapters declared with {@link LdioConnector} are beans named after their class, so they are matched on
	 * {@link LdioConnector#name()}. Legacy adapters are beans named after the connector.
	 */
	private LdioAdapterConfigurator findAdapterConfigurator(String adapterName) {
		return beanFactory.getBeansOfType(LdioAdapterConfigurator.class).entrySet().stream()
				.filter(entry -> adapterName.equals(connectorName(entry.getKey())))
				.map(Map.Entry::getValue)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown adapter \"%s\" in %s".formatted(adapterName, NAME)));
	}

	private String connectorName(String beanName) {
		LdioConnector connector = beanFactory.findAnnotationOnBean(beanName, LdioConnector.class);
		return connector != null ? connector.name() : beanName;
	}
}
