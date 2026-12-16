package org.openldes.ldio;

import org.openldes.ldi.SkolemisationTransformer;
import org.openldes.ldio.config.LdioSkolemisationTransformer;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

@LdioConnector(
		name = LdioSkolemisationTransformer.NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Replaces blank nodes by skolem IRIs in the given domain.",
		properties = @LdioProperty(name = LdioSkolemisationTransformerConnector.SKOLEM_DOMAIN, required = true,
				type = PropertyType.URI,
				description = "Skolemisation domain",
				example = "http://example.com",
				supportedValues = "Any valid URI"))
public class LdioSkolemisationTransformerConnector implements LdioTransformerConfigurator {
	public static final String SKOLEM_DOMAIN = "skolem-domain";

	@Override
	public LdioTransformer configure(ComponentProperties config) {
		String skolemDomain = config.getProperty(SKOLEM_DOMAIN);
		return new LdioSkolemisationTransformer(new SkolemisationTransformer(skolemDomain));
	}
}
