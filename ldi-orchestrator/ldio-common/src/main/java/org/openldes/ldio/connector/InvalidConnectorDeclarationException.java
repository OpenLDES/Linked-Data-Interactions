package org.openldes.ldio.connector;

/**
 * Thrown at startup when an {@link LdioConnector} declaration is inconsistent, or when two connectors use the same
 * name. A developer error: the connector must be fixed, LDIO does not start.
 */
public class InvalidConnectorDeclarationException extends RuntimeException {

	public InvalidConnectorDeclarationException(Class<?> configuratorClass, String reason) {
		super("Invalid @LdioConnector on %s: %s".formatted(configuratorClass.getName(), reason));
	}

	public InvalidConnectorDeclarationException(String message) {
		super(message);
	}
}
