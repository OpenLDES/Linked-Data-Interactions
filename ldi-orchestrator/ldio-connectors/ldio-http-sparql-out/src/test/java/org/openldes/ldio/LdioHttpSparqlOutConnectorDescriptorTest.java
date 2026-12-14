package org.openldes.ldio;

import org.junit.jupiter.api.Test;
import org.openldes.ldio.connector.ConnectorDescriptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class LdioHttpSparqlOutConnectorDescriptorTest {

	@Test
	void declarationIsValid() {
		assertDoesNotThrow(() -> ConnectorDescriptor.of(LdioHttpSparqlOutConnector.class, null));
	}
}
