package org.openldes.ldio.connector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything LDIO knows about a connector: from its {@link LdioConnector} annotation, or only its name and (when it
 * can be derived) its type for a legacy connector registered as a plain {@code @Bean}.
 *
 * @param type     null for a legacy connector whose bean only implements the generic {@code LdioConfigurator}
 * @param declared true when declared with {@link LdioConnector}; only declared connectors are validated
 * @param origin   jar (or classes directory) the configurator was loaded from, when known
 */
public record ConnectorDescriptor(String name,
                                  ConnectorType type,
                                  String description,
                                  List<PropertyDescriptor> properties,
                                  AdapterUsage adapter,
                                  boolean declared,
                                  String origin) {

	/**
	 * Reads and checks the {@link LdioConnector} declaration of a configurator class.
	 *
	 * @throws InvalidConnectorDeclarationException when the declaration is inconsistent
	 */
	public static ConnectorDescriptor of(Class<?> configuratorClass, String origin) {
		LdioConnector connector = configuratorClass.getAnnotation(LdioConnector.class);
		if (connector == null) {
			throw new InvalidConnectorDeclarationException(configuratorClass, "missing @LdioConnector");
		}
		String name = connector.name();
		if (name.isBlank()) {
			throw new InvalidConnectorDeclarationException(configuratorClass, "name must not be blank");
		}
		if (!connector.type().isImplementedBy(configuratorClass)) {
			throw new InvalidConnectorDeclarationException(configuratorClass, "type %s requires implementing %s"
					.formatted(connector.type(), connector.type().configuratorInterface().getSimpleName()));
		}
		checkAdapterUsage(configuratorClass, connector);

		List<PropertyDescriptor> properties = new ArrayList<>();
		for (LdioProperty property : connector.properties()) {
			properties.add(PropertyDescriptor.of(property));
		}
		for (Class<?> groupClass : connector.propertyGroups()) {
			LdioPropertyGroup group = groupClass.getAnnotation(LdioPropertyGroup.class);
			if (group == null) {
				throw new InvalidConnectorDeclarationException(configuratorClass,
						"property group %s is not annotated with @LdioPropertyGroup".formatted(groupClass.getName()));
			}
			for (LdioProperty property : group.properties()) {
				properties.add(PropertyDescriptor.of(property, group));
			}
		}
		checkProperties(configuratorClass, properties);

		return new ConnectorDescriptor(name, connector.type(), connector.description(), List.copyOf(properties),
				connector.adapter(), true, origin);
	}

	public static ConnectorDescriptor legacy(String name, ConnectorType type, String origin) {
		return new ConnectorDescriptor(name, type, "", List.of(), AdapterUsage.NOT_APPLICABLE, false, origin);
	}

	private static void checkAdapterUsage(Class<?> configuratorClass, LdioConnector connector) {
		boolean isInput = connector.type() == ConnectorType.INPUT;
		if (isInput && connector.adapter() == AdapterUsage.NOT_APPLICABLE) {
			throw new InvalidConnectorDeclarationException(configuratorClass,
					"an input must declare adapter = REQUIRED or NONE");
		}
		if (!isInput && connector.adapter() != AdapterUsage.NOT_APPLICABLE) {
			throw new InvalidConnectorDeclarationException(configuratorClass,
					"adapter can only be declared on an input");
		}
	}

	private static void checkProperties(Class<?> configuratorClass, List<PropertyDescriptor> properties) {
		Set<String> names = new HashSet<>();
		for (PropertyDescriptor property : properties) {
			if (!names.add(property.normalisedName())) {
				throw new InvalidConnectorDeclarationException(configuratorClass,
						"property \"%s\" is declared more than once".formatted(property.name()));
			}
			if (property.type() == PropertyType.ENUM && property.allowedValues().isEmpty()) {
				throw new InvalidConnectorDeclarationException(configuratorClass,
						"ENUM property \"%s\" needs allowedValues".formatted(property.name()));
			}
			if (property.hasDefault() && !property.isValid(property.defaultValue())) {
				throw new InvalidConnectorDeclarationException(configuratorClass,
						"default \"%s\" of property \"%s\" is not a valid %s"
								.formatted(property.defaultValue(), property.name(), property.type()));
			}
		}
	}
}
