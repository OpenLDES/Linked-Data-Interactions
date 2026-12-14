package docsfixture;

import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

@LdioConnector(name = "Fixture:AcmeOut", type = ConnectorType.OUTPUT, description = "Sends to Acme.",
		properties = {
				@LdioProperty(name = "endpoint", type = PropertyType.URI, required = true, example = "http://example.com/acme",
						description = "Target url."),
				@LdioProperty(name = "mode", type = PropertyType.ENUM, allowedValues = {"ONE", "BATCH"}, defaultValue = "ONE",
						description = "How to send: one | batch."),
				@LdioProperty(name = "batch-size", type = PropertyType.INTEGER, defaultValue = "10", example = "100",
						description = "Members per batch.")
		},
		propertyGroups = AcmeAuthGroup.class)
public class AcmeOutConnector implements LdioOutputConfigurator {
	@Override
	public LdiComponent configure(ComponentProperties properties) {
		return null;
	}
}
