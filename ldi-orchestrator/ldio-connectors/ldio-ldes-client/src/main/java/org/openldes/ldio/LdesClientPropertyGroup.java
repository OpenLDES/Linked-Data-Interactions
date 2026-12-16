package org.openldes.ldio;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;
import org.openldes.ldio.connector.PropertyType;

import static org.openldes.ldio.LdioLdesClientPropertyKeys.*;

/**
 * The LDES client properties read by {@link LdioLdesClientProperties} and
 * {@link org.openldes.ldio.config.LdesClientRepositoriesFactory}, shared by {@code Ldio:LdesClient} and
 * {@code Ldio:LdesClientConnector}.
 * <p>
 * {@code enable-exactly-once} and {@code materialisation.enabled} have no declared default on purpose: the client
 * derives the first from the second, and warns when the second is not configured. The state persistence properties come from
 * {@link org.openldes.ldio.connector.groups.StatePersistencePropertyGroup}.
 */
@LdioPropertyGroup(
		id = "ldes-client",
		description = "LDES client: sources and version materialisation",
		properties = {
				@LdioProperty(name = URLS, type = PropertyType.LIST, required = true,
						description = "List of URLs of the LDES data sources",
						example = "http://localhost:8080/my-ldes",
						supportedValues = "HTTP and HTTPS URLs"),
				@LdioProperty(name = SOURCE_FORMAT,
						description = "The 'Content-Type' that should be requested to the server",
						defaultValue = "text/turtle",
						example = "application/n-quads",
						supportedValues = "Any type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax)"),
				@LdioProperty(name = USE_EXACTLY_ONCE_FILTER, type = PropertyType.BOOLEAN,
						description = "Indicates whether a member must be sent exactly once or at least once. Defaults to true, or to false when materialisation.enabled is true",
						example = "true"),
				@LdioProperty(name = USE_VERSION_MATERIALISATION, type = PropertyType.BOOLEAN,
						description = "Indicates if the client should return state-objects (true) or version-objects (false). Defaults to false",
						example = "true"),
				@LdioProperty(name = USE_LATEST_STATE_FILTER, type = PropertyType.BOOLEAN,
						description = "Indicates whether all state or only the latest state must be sent",
						defaultValue = "true",
						example = "false")
		})
public final class LdesClientPropertyGroup {
	private LdesClientPropertyGroup() {
	}
}
