package org.openldes.ldio.connector;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Value type of an {@link LdioProperty}. Used to validate pipeline configuration before a component is created.
 */
public enum PropertyType {
	STRING,
	BOOLEAN,
	INTEGER,
	/** ISO 8601 duration, e.g. {@code PT30S}. */
	DURATION,
	/** Absolute URI, e.g. {@code http://example.com/endpoint}. */
	URI,
	/** One of {@link LdioProperty#allowedValues()} (case-insensitive). */
	ENUM,
	/** A YAML list; stored as {@code key.0}, {@code key.1}, ... or as a single value. */
	LIST;

	private static final Pattern INTEGER_PATTERN = Pattern.compile("[-+]?\\d+");

	/**
	 * @param value         the configured value, never null
	 * @param allowedValues the allowed values, only used for {@link #ENUM}
	 * @return true when the value is valid for this type
	 */
	public boolean isValid(String value, List<String> allowedValues) {
		return switch (this) {
			case STRING, LIST -> true;
			case BOOLEAN -> "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
			case INTEGER -> INTEGER_PATTERN.matcher(value.trim()).matches();
			case DURATION -> isDuration(value);
			case URI -> isAbsoluteUri(value);
			case ENUM -> allowedValues.stream().anyMatch(value::equalsIgnoreCase);
		};
	}

	private static boolean isDuration(String value) {
		try {
			Duration.parse(value.trim());
			return true;
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static boolean isAbsoluteUri(String value) {
		try {
			return java.net.URI.create(value.trim()).isAbsolute();
		} catch (IllegalArgumentException e) {
			return false;
		}
	}
}
