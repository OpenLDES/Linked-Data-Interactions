package org.openldes.ldio;

import org.openldes.ldi.NgsiV2ToLdAdapter;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioNgsiV2ToLdAdapterConnector.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.ADAPTER,
		description = "Transforms an NGSI V2 input into NGSI LD.",
		properties = {
				@LdioProperty(name = LdioNgsiV2ToLdAdapterConnector.CORE_CONTEXT, required = true,
						description = "URI of a core json-ld context.",
						example = "http://example.com/my-api",
						supportedValues = "HTTP and HTTPS urls"),
				@LdioProperty(name = LdioNgsiV2ToLdAdapterConnector.LD_CONTEXT,
						description = "URI of a custom json-ld context.",
						example = "http://example.com/my-api",
						supportedValues = "HTTP and HTTPS urls"),
				@LdioProperty(name = LdioNgsiV2ToLdAdapterConnector.DATA_IDENTIFIER, required = true,
						description = "Identifier that points to data in provided json.",
						example = "data")
		})
public class LdioNgsiV2ToLdAdapterConnector implements LdioAdapterConfigurator {
	public static final String NAME = "Ldio:NgsiV2ToLdAdapter";
	public static final String DATA_IDENTIFIER = "data-identifier";
	public static final String CORE_CONTEXT = "core-context";
	public static final String LD_CONTEXT = "ld-context";

	@Override
	public LdiAdapter configure(ComponentProperties config) {
		String dataIdentifier = config.getProperty(DATA_IDENTIFIER);
		String coreContext = config.getProperty(CORE_CONTEXT);
		String ldContext = config.getOptionalProperty(LD_CONTEXT).orElse(null);
		return new NgsiV2ToLdAdapter(dataIdentifier, coreContext, ldContext);
	}
}
