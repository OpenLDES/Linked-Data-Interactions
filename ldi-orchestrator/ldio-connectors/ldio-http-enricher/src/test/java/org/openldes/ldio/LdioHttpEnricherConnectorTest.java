package org.openldes.ldio;

import org.junit.jupiter.api.Test;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.support.GenericApplicationContext;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class LdioHttpEnricherConnectorTest {
	private static final LdiAdapter DECLARED_ADAPTER = mock(LdiAdapter.class);
	private static final LdiAdapter LEGACY_ADAPTER = mock(LdiAdapter.class);

	@Test
	void findsAdaptersDeclaredWithLdioConnectorAndLegacyAdapters() {
		try (var context = new GenericApplicationContext()) {
			context.registerBean(DeclaredAdapter.class);
			context.registerBean("EnricherTest:LegacyAdapter", LdioAdapterConfigurator.class,
					() -> properties -> LEGACY_ADAPTER);
			context.refresh();
			var connector = new LdioHttpEnricherConnector(context);

			assertNotNull(connector.configure(config("EnricherTest:DeclaredAdapter")));
			assertNotNull(connector.configure(config("EnricherTest:LegacyAdapter")));
			assertThrows(IllegalArgumentException.class, () -> connector.configure(config("EnricherTest:Unknown")));
		}
	}

	private static ComponentProperties config(String adapterName) {
		return new ComponentProperties("pipeline", LdioHttpEnricher.NAME, Map.of(
				"adapter.name", adapterName,
				"url-property-path", "<http://example.org/url>"));
	}

	@LdioConnector(name = "EnricherTest:DeclaredAdapter", type = ConnectorType.ADAPTER)
	static class DeclaredAdapter implements LdioAdapterConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return DECLARED_ADAPTER;
		}
	}
}
