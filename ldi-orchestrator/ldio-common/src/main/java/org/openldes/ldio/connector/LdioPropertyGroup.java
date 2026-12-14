package org.openldes.ldio.connector;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A reusable set of properties shared by several connectors, referenced from
 * {@link LdioConnector#propertyGroups()}.
 * <p>
 * With a {@link #prefix()}, each property is registered as {@code <prefix>.<name>} (e.g. {@code rdf-writer.content-type}).
 * Without one, property names are used as declared, which also allows groups that span several prefixes
 * (e.g. {@code auth.type} and {@code retries.max}) or top-level properties shared by several connectors.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LdioPropertyGroup {

	/**
	 * Unique identifier of the group, e.g. {@code rdf-writer}. Also the name of its generated docs file.
	 */
	String id();

	/**
	 * Prefix added to every property name, without the trailing dot. Empty for no prefix.
	 */
	String prefix() default "";

	String description() default "";

	LdioProperty[] properties();
}
