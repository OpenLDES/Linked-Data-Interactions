package org.openldes.ldio.connector;

import org.springframework.core.annotation.AliasFor;
import org.springframework.stereotype.Component;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares an LDIO connector: put it on the configurator class (an implementation of
 * {@code LdioInputConfigurator}, {@code LdioAdapterConfigurator}, {@code LdioTransformerConfigurator} or
 * {@code LdioOutputConfigurator}).
 * <p>
 * The class becomes a Spring bean named after, and registered under, {@link #name()},
 * the name used in pipeline definitions. Its properties are validated, and their defaults applied, before the
 * component is configured.
 * <p>
 * Built-in connectors under {@code org.openldes.ldio} are found by component scanning. External connectors list
 * their annotated classes in
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}.
 *
 * <pre>{@code
 * @LdioConnector(
 *         name = "Acme:MyOut",
 *         type = ConnectorType.OUTPUT,
 *         description = "Sends models to Acme.",
 *         properties = @LdioProperty(name = "endpoint", type = PropertyType.URI, required = true,
 *                 description = "Target url."))
 * public class AcmeOutConnector implements LdioOutputConfigurator { ... }
 * }</pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Component
public @interface LdioConnector {

	/**
	 * Name used in pipeline definitions, e.g. {@code Ldio:HttpOut}. Must be unique across all loaded connectors.
	 * Use your own prefix for external connectors.
	 * <p>
	 * Also the Spring bean name, so the configurator can be looked up by it, as with the {@code @Bean("<name>")}
	 * configurators this annotation replaces.
	 */
	@AliasFor(annotation = Component.class, attribute = "value")
	String name();

	ConnectorType type();

	String description() default "";

	LdioProperty[] properties() default {};

	/**
	 * Reusable sets of properties, each a class annotated with {@link LdioPropertyGroup}.
	 */
	Class<?>[] propertyGroups() default {};

	/**
	 * Inputs only: whether the input needs an adapter. Must be {@link AdapterUsage#REQUIRED} or
	 * {@link AdapterUsage#NONE} for inputs, and is not allowed on other types.
	 */
	AdapterUsage adapter() default AdapterUsage.NOT_APPLICABLE;
}
