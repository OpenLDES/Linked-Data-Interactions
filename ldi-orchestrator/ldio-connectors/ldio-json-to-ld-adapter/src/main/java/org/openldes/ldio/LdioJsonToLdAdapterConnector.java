package org.openldes.ldio;

import org.openldes.ldi.JsonToLdAdapter;
import org.openldes.ldi.rdf.parser.JenaContextProvider;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioJsonToLdAdapterConnector.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.ADAPTER,
		description = "Receives json messages and adds a linked data context to transform the messages to json-ld.",
		properties = {
				@LdioProperty(name = LdioJsonToLdAdapterConnector.CONTEXT, required = true,
						description = "URI of json-ld context Or an JSON-LD context object.",
						example = "http://example.com/my-api",
						supportedValues = "URI or Json Object (containing \"@context\" entry)"),
				@LdioProperty(name = LdioJsonToLdAdapterConnector.FORCE_CONTENT_TYPE, type = PropertyType.BOOLEAN,
						description = "Flag that indicates if `application/json` should be forced as mime type.",
						defaultValue = "false",
						example = "true"),
				@LdioProperty(name = LdioJsonToLdAdapterConnector.MAX_JSONLD_CACHE_CAPACITY, type = PropertyType.INTEGER,
						description = "After retrieving an external JSON-LD context, it is cached for reuse. This property allows to specify the size of this cache (number of stored contexts).",
						defaultValue = "100",
						example = "100")
		})
public class LdioJsonToLdAdapterConnector implements LdioAdapterConfigurator {
	public static final String NAME = "Ldio:JsonToLdAdapter";
	public static final String CONTEXT = "context";
	public static final String FORCE_CONTENT_TYPE = "force-content-type";
	public static final String MAX_JSONLD_CACHE_CAPACITY = "max-jsonld-cache-capacity";

	@Override
	public LdiComponent configure(ComponentProperties config) {
		String coreContext = config.getProperty(CONTEXT);
		boolean forceContentType = config.getOptionalBoolean(FORCE_CONTENT_TYPE).orElse(false);

		final int maxCacheCapacity = config.getOptionalInteger(MAX_JSONLD_CACHE_CAPACITY).orElse(100);
		final var context = JenaContextProvider.create().withMaxJsonLdCacheCapacity(maxCacheCapacity).getContext();
		return new JsonToLdAdapter(coreContext, forceContentType, context);
	}
}
