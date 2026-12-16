package org.openldes.ldio.connector;

import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.util.Arrays;
import java.util.List;

/**
 * Runtime form of an {@link LdioProperty}.
 *
 * @param name         full property name as declared, including the group prefix, e.g. {@code rdf-writer.content-type}
 * @param group        {@link LdioPropertyGroup#id()} of the group it comes from, or null
 * @param defaultValue    null when there is no default
 * @param supportedValues human-readable description of the accepted values, or null to derive it from the type
 */
public record PropertyDescriptor(String name,
                                 String group,
                                 String description,
                                 PropertyType type,
                                 boolean required,
                                 String defaultValue,
                                 String example,
                                 List<String> allowedValues,
                                 String supportedValues,
                                 boolean sensitive) {

	public static PropertyDescriptor of(LdioProperty property) {
		return of(property, null, "");
	}

	public static PropertyDescriptor of(LdioProperty property, LdioPropertyGroup group) {
		return of(property, group.id(), group.prefix());
	}

	private static PropertyDescriptor of(LdioProperty property, String groupId, String prefix) {
		String name = prefix.isEmpty() ? property.name() : prefix + "." + property.name();
		return new PropertyDescriptor(
				name,
				groupId,
				property.description(),
				property.type(),
				property.required(),
				emptyToNull(property.defaultValue()),
				emptyToNull(property.example()),
				Arrays.asList(property.allowedValues()),
				emptyToNull(property.supportedValues()),
				property.sensitive());
	}

	private static String emptyToNull(String value) {
		return value.isEmpty() ? null : value;
	}

	/**
	 * @return the name as it is stored in {@link ComponentProperties#getConfig()}
	 */
	public String normalisedName() {
		return ComponentProperties.normaliseKey(name);
	}

	public boolean hasDefault() {
		return defaultValue != null;
	}

	public boolean isValid(String value) {
		return type.isValid(value, allowedValues);
	}
}
