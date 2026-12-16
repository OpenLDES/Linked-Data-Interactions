package org.openldes.ldio;

import org.junit.jupiter.api.Test;
import org.openldes.ldio.connector.ConnectorDescriptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LdioRepositorySinkConnectorTest {

	@Test
	void declarationIsValid() {
		ConnectorDescriptor descriptor = ConnectorDescriptor.of(LdioRepositorySinkConnector.class, null);

		assertTrue(descriptor.declared());
		assertEquals("Ldio:RepositorySink", descriptor.name());
	}
}
