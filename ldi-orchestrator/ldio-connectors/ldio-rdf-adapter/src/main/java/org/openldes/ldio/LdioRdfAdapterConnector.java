package org.openldes.ldio;

import org.openldes.ldi.RdfAdapter;
import org.openldes.ldi.rdf.parser.JenaContextProvider;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

@LdioConnector(
		name = LdioRdfAdapterConnector.NAME,
		type = ConnectorType.ADAPTER,
		description = "Parses RDF content into a Linked Data model, based on the content type. Only RDF mime types are supported.",
		properties = @LdioProperty(name = LdioRdfAdapterConnector.MAX_JSONLD_CACHE_CAPACITY, type = PropertyType.INTEGER,
				defaultValue = "100", example = "100",
				description = "After retrieving an external JSON-LD context, it is cached for reuse. This property allows to "
						+ "specify the size of this cache (number of stored contexts)."))
public class LdioRdfAdapterConnector implements LdioAdapterConfigurator {
	public static final String NAME = "Ldio:RdfAdapter";
	public static final String MAX_JSONLD_CACHE_CAPACITY = "max-jsonld-cache-capacity";

	@Override
	public LdiAdapter configure(ComponentProperties config) {
		final int maxCacheCapacity = config.getOptionalInteger(MAX_JSONLD_CACHE_CAPACITY).orElse(100);
		final var context = JenaContextProvider.create().withMaxJsonLdCacheCapacity(maxCacheCapacity).getContext();
		return new RdfAdapter(context);
	}
}
