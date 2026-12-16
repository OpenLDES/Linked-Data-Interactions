package org.openldes.ldio.connector;

import org.openldes.ldio.pipeline.creation.LdioAdapterConfigurator;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;

import java.util.Arrays;
import java.util.Optional;

/**
 * The kind of component an {@link LdioConnector} provides, with the configurator interface it must implement.
 */
public enum ConnectorType {
	INPUT(LdioInputConfigurator.class),
	ADAPTER(LdioAdapterConfigurator.class),
	TRANSFORMER(LdioTransformerConfigurator.class),
	OUTPUT(LdioOutputConfigurator.class);

	private final Class<?> configuratorInterface;

	ConnectorType(Class<?> configuratorInterface) {
		this.configuratorInterface = configuratorInterface;
	}

	public Class<?> configuratorInterface() {
		return configuratorInterface;
	}

	public boolean isImplementedBy(Class<?> configuratorClass) {
		return configuratorInterface.isAssignableFrom(configuratorClass);
	}

	/**
	 * @return the type whose configurator interface the given class implements, or empty when it implements none
	 * (e.g. a legacy bean declared as the generic {@code LdioConfigurator})
	 */
	public static Optional<ConnectorType> ofConfiguratorClass(Class<?> configuratorClass) {
		return Arrays.stream(values())
				.filter(type -> type.isImplementedBy(configuratorClass))
				.findFirst();
	}
}
