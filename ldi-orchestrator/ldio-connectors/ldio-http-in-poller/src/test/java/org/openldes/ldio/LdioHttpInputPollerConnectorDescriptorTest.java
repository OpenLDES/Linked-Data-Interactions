package org.openldes.ldio;

import org.junit.jupiter.api.Test;
import org.openldes.ldio.connector.ConnectorDescriptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class LdioHttpInputPollerConnectorDescriptorTest {

	@Test
	void declarationIsValid() {
		assertDoesNotThrow(() -> ConnectorDescriptor.of(LdioHttpInputPollerConnector.class, null));
	}
}
