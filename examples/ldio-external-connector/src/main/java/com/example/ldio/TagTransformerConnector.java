package com.example.ldio;

import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

/**
 * Registers {@link TagTransformer} with LDIO.
 * <p>
 * {@code @LdioConnector} makes this configurator a bean named after the component name, declares the properties
 * (validated before {@link #configure} is called, and used for the generated docs) and is listed in
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}, so LDIO picks it up from
 * any package: no need to live under {@code org.openldes.ldio}.
 */
@LdioConnector(
		name = TagTransformer.NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Adds <subject> ex:taggedBy \"<tag>\" to every subject of the model.",
		properties = @LdioProperty(name = TagTransformerConnector.TAG, required = true, example = "external-connector",
				description = "Value of the ex:taggedBy triple added to every subject."))
public class TagTransformerConnector implements LdioTransformerConfigurator {
	public static final String TAG = "tag";

	@Override
	public LdioTransformer configure(ComponentProperties properties) {
		return new TagTransformer(properties.getProperty(TAG));
	}
}
