package org.openldes.ldio.connector;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A configuration property of an {@link LdioConnector} or {@link LdioPropertyGroup}.
 * <p>
 * Names are matched like {@code ComponentProperties} does: case-insensitive, ignoring {@code -} and {@code _}.
 * Nested properties use dots, e.g. {@code rdf-writer.content-type}.
 */
@Target({})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LdioProperty {

	String name();

	String description();

	PropertyType type() default PropertyType.STRING;

	boolean required() default false;

	/**
	 * Applied when the property is not configured. Empty means no default.
	 * A property with a default is never reported as missing, so {@link #required()} is redundant with it.
	 */
	String defaultValue() default "";

	String example() default "";

	/**
	 * Allowed values for {@link PropertyType#ENUM} (compared case-insensitively).
	 */
	String[] allowedValues() default {};

	/**
	 * Optional human-readable description of the accepted values, Markdown allowed, e.g.
	 * {@code Any type supported by [Apache Jena](https://jena.apache.org/...)}. Used in the generated docs instead of
	 * the description derived from {@link #type()} and {@link #allowedValues()}. Not used for validation.
	 */
	String supportedValues() default "";

	/**
	 * Secret values (passwords, client secrets, ...): never shown in validation messages.
	 */
	boolean sensitive() default false;
}
