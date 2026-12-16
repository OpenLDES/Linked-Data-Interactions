package docsfixture;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;

@LdioConnector(name = "Fixture:PlainIn", type = ConnectorType.INPUT, adapter = AdapterUsage.NONE)
public class PlainInConnector implements LdioInputConfigurator {
	@Override
	public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher eventPublisher,
	                           ComponentProperties properties) {
		return null;
	}
}
