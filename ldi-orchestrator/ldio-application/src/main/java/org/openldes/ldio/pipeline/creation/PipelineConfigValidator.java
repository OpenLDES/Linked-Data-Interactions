package org.openldes.ldio.pipeline.creation;

import org.openldes.ldio.connector.ConnectorDescriptor;
import org.openldes.ldio.connector.LdioConnectorRegistry;
import org.openldes.ldio.connector.PropertyDescriptor;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentDefinition;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.openldes.ldio.pipeline.exception.PipelineValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.openldes.ldio.pipeline.OrchestratorConfig.DEBUG;
import static org.openldes.ldio.pipeline.OrchestratorConfig.ORCHESTRATOR_NAME;

/**
 * Checks the configuration of every component of a pipeline against its {@code @LdioConnector} declaration, before
 * any component is created, and applies the declared defaults.
 * <ul>
 *     <li>unknown component name: {@link InvalidComponentException}</li>
 *     <li>missing required property, or a value that does not match the declared type: collected and thrown together
 *     as {@link PipelineValidationException}</li>
 *     <li>undeclared property: warning only</li>
 * </ul>
 * Legacy connectors (no {@code @LdioConnector}) are not validated.
 */
public class PipelineConfigValidator {
	private static final Logger log = LoggerFactory.getLogger(PipelineConfigValidator.class);
	/** Properties LDIO itself reads for every component. */
	private static final Set<String> COMMON_PROPERTIES = Set.of(
			ComponentProperties.normaliseKey(DEBUG),
			ComponentProperties.normaliseKey(ORCHESTRATOR_NAME));
	private static final Pattern LIST_INDEX = Pattern.compile("\\.\\d+(?=\\.|$)");

	private final LdioConnectorRegistry registry;

	public PipelineConfigValidator(LdioConnectorRegistry registry) {
		this.registry = registry;
	}

	public void validate(PipelineConfig config) {
		String pipeline = config.getName();
		List<String> errors = new ArrayList<>();

		validate(pipeline, config.getInput().getName(), config.getInput().getConfig(), errors);
		if (config.getInput().getAdapter() != null) {
			validate(pipeline, config.getInput().getAdapter(), errors);
		}
		config.getTransformers().forEach(transformer -> validate(pipeline, transformer, errors));
		config.getOutputs().forEach(output -> validate(pipeline, output, errors));

		if (!errors.isEmpty()) {
			throw new PipelineValidationException(pipeline, errors);
		}
	}

	private void validate(String pipeline, ComponentDefinition component, List<String> errors) {
		validate(pipeline, component.getName(), component.getConfig(), errors);
	}

	private void validate(String pipeline, String componentName, ComponentProperties properties, List<String> errors) {
		ConnectorDescriptor descriptor = registry.find(componentName)
				.orElseThrow(() -> new InvalidComponentException(pipeline, componentName))
				.descriptor();
		if (!descriptor.declared()) {
			return;
		}
		Map<String, String> config = properties.getConfig();

		for (PropertyDescriptor property : descriptor.properties()) {
			String key = property.normalisedName();
			String value = config.get(key);
			if (value == null && !isPresentAsList(config, key)) {
				if (property.hasDefault()) {
					config.put(key, property.defaultValue());
				} else if (property.required()) {
					errors.add("%s: missing required property \"%s\"".formatted(componentName, property.name()));
				}
			} else if (value != null && !property.isValid(value)) {
				errors.add("%s: property \"%s\" has value %s, expected %s".formatted(componentName, property.name(),
						property.sensitive() ? "<hidden>" : "\"" + value + "\"", expected(property)));
			}
		}

		config.keySet().stream()
				.filter(key -> !isDeclared(descriptor, key))
				.forEach(key -> log.warn("Pipeline \"{}\": {}: unknown property \"{}\" is ignored",
						sanitiseForLog(pipeline), sanitiseForLog(componentName), sanitiseForLog(key)));
	}

	/**
	 * Pipeline names and property keys can come from an HTTP request body: replace line breaks and tabs so they
	 * cannot forge extra log lines.
	 */
	private static String sanitiseForLog(String value) {
		return value == null ? null : value.replaceAll("[\n\r\t]", "_");
	}

	private static boolean isPresentAsList(Map<String, String> config, String key) {
		return config.containsKey(key + ".0");
	}

	/**
	 * A configured key is declared when it equals a declared property, or lies below one (nested objects and list
	 * elements, e.g. {@code http.headers.0.key} below {@code http.headers}).
	 */
	private static boolean isDeclared(ConnectorDescriptor descriptor, String key) {
		if (COMMON_PROPERTIES.contains(key)) {
			return true;
		}
		String withoutListIndexes = LIST_INDEX.matcher(key).replaceAll("");
		return descriptor.properties().stream()
				.map(PropertyDescriptor::normalisedName)
				.anyMatch(name -> name.equals(withoutListIndexes) || withoutListIndexes.startsWith(name + "."));
	}

	private static String expected(PropertyDescriptor property) {
		return switch (property.type()) {
			case ENUM -> "one of " + property.allowedValues();
			case BOOLEAN -> "true or false";
			case INTEGER -> "an integer";
			case DURATION -> "an ISO 8601 duration (e.g. PT30S)";
			case URI -> "an absolute URI";
			default -> "a " + property.type().name().toLowerCase();
		};
	}
}
