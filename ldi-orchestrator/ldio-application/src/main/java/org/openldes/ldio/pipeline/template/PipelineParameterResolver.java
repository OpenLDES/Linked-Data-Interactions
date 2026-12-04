package org.openldes.ldio.pipeline.template;

import org.openldes.ldio.pipeline.exception.PipelineParameterException;
import org.openldes.ldio.pipeline.web.dto.ComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.InputComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves pipeline parameters: replaces every <code>{{name}}</code> in the name, the description and the (flattened)
 * config values of a pipeline definition by the value of that parameter.
 * <p>
 * Parameters are resolved once, when a pipeline is created, never per message. Resolution is plain text replacement:
 * values are inserted as-is. <code>\{{</code> produces a literal <code>{{</code>.
 */
@Component
public class PipelineParameterResolver {
	public static final String PARAMETER_NAME_PATTERN = "[a-zA-Z0-9_-]+";
	private static final String PLACEHOLDER_START = "{{";
	private static final String ESCAPED_PLACEHOLDER_START = "\\{{";
	/**
	 * Alternatives, in order: an escaped <code>\{{</code>, a valid reference <code>{{name}}</code> (group 1), or any
	 * other <code>{{</code>, which is malformed.
	 */
	private static final Pattern TOKEN = Pattern.compile("\\\\\\{\\{|\\{\\{(" + PARAMETER_NAME_PATTERN + ")}}|\\{\\{");
	private static final Pattern VALID_PARAMETER_NAME = Pattern.compile(PARAMETER_NAME_PATTERN);

	/**
	 * @return <code>true</code> when the definition declares no parameters and contains no <code>{{</code>, so no
	 * resolution step is needed at all
	 */
	public boolean isStatic(PipelineConfigTO definition) {
		if (definition.parameters() != null && !definition.parameters().isEmpty()) {
			return false;
		}
		List<String> containsPlaceholder = new ArrayList<>();
		forEachValue(definition, (location, value) -> {
			if (value != null && value.contains(PLACEHOLDER_START)) {
				containsPlaceholder.add(location);
			}
		});
		return containsPlaceholder.isEmpty();
	}

	/**
	 * Validates a definition without values: parameter names are valid and every placeholder is well-formed and
	 * declared.
	 *
	 * @param definition the pipeline definition
	 * @return warnings, one per declared parameter that is used nowhere
	 * @throws PipelineParameterException listing every problem found
	 */
	public List<String> validateDefinition(PipelineConfigTO definition) {
		Map<String, String> declared = declaredParameters(definition);
		List<String> problems = new ArrayList<>();
		declared.keySet().stream()
				.filter(name -> name == null || !VALID_PARAMETER_NAME.matcher(name).matches())
				.forEach(name -> problems.add("parameter name \"%s\" must match %s".formatted(name, PARAMETER_NAME_PATTERN)));

		Set<String> used = new LinkedHashSet<>();
		forEachValue(definition, (location, value) -> scan(location, value, used, problems));
		used.stream()
				.filter(name -> !declared.containsKey(name))
				.forEach(name -> problems.add("parameter \"%s\" is used but not declared in \"parameters\"".formatted(name)));

		if (!problems.isEmpty()) {
			throw new PipelineParameterException(definition.name(), problems);
		}
		return declared.keySet().stream()
				.filter(name -> !used.contains(name))
				.map(name -> "Pipeline \"%s\": parameter \"%s\" is declared but used nowhere".formatted(definition.name(), name))
				.toList();
	}

	/**
	 * Resolves all parameters of a definition.
	 *
	 * @param definition the pipeline definition
	 * @param values     the parameter values; declared parameters without a value fall back to their default
	 * @return the expanded definition, without parameters and without placeholders
	 * @throws PipelineParameterException listing every problem found: invalid definition, unknown values, missing
	 *                                    required values
	 */
	public PipelineConfigTO resolve(PipelineConfigTO definition, Map<String, String> values) {
		Map<String, String> given = values == null ? Map.of() : values;
		if (isStatic(definition)) {
			if (!given.isEmpty()) {
				throw new PipelineParameterException(definition.name(), given.keySet().stream()
						.map("unknown parameter \"%s\""::formatted).toList());
			}
			return definition;
		}
		validateDefinition(definition);

		Map<String, String> declared = declaredParameters(definition);
		List<String> problems = new ArrayList<>();
		given.keySet().stream()
				.filter(name -> !declared.containsKey(name))
				.forEach(name -> problems.add("unknown parameter \"%s\"".formatted(name)));

		Map<String, String> effective = new LinkedHashMap<>();
		declared.forEach((name, defaultValue) -> {
			String value = isEmpty(given.get(name)) ? defaultValue : given.get(name);
			if (isEmpty(value)) {
				problems.add("missing value for required parameter \"%s\"".formatted(name));
			} else {
				effective.put(name, value);
			}
		});

		if (!problems.isEmpty()) {
			throw new PipelineParameterException(definition.name(), problems);
		}
		return substitute(definition, value -> substitute(value, effective));
	}

	private static Map<String, String> declaredParameters(PipelineConfigTO definition) {
		return definition.parameters() == null ? Map.of() : definition.parameters();
	}

	private static boolean isEmpty(String value) {
		return value == null || value.isEmpty();
	}

	private static void scan(String location, String value, Set<String> used, List<String> problems) {
		if (value == null || !value.contains(PLACEHOLDER_START)) {
			return;
		}
		Matcher matcher = TOKEN.matcher(value);
		while (matcher.find()) {
			if (matcher.group(1) != null) {
				used.add(matcher.group(1));
			} else if (!matcher.group().equals(ESCAPED_PLACEHOLDER_START)) {
				problems.add(("%s: \"{{\" at position %d is not a valid parameter reference. Use {{name}} with a name " +
				              "matching %s, or \\{{ for a literal \"{{\"").formatted(location, matcher.start(), PARAMETER_NAME_PATTERN));
			}
		}
	}

	private static String substitute(String value, Map<String, String> parameters) {
		if (value == null || !value.contains(PLACEHOLDER_START)) {
			return value;
		}
		Matcher matcher = TOKEN.matcher(value);
		StringBuilder result = new StringBuilder();
		while (matcher.find()) {
			String replacement = matcher.group(1) != null
					? parameters.get(matcher.group(1))
					: PLACEHOLDER_START; // an escaped \{{; malformed {{ was rejected by validateDefinition
			matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private static PipelineConfigTO substitute(PipelineConfigTO definition, UnaryOperator<String> substitution) {
		InputComponentDefinitionTO input = definition.input() == null ? null : new InputComponentDefinitionTO(
				definition.input().getName(),
				definition.input().getAdapter().map(adapter -> substitute(adapter, substitution)).orElse(null),
				substitute(definition.input().getConfig(), substitution));
		return new PipelineConfigTO(
				substitution.apply(definition.name()),
				substitution.apply(definition.description()),
				null,
				input,
				definition.transformers() == null ? null : definition.transformers().stream().map(component -> substitute(component, substitution)).toList(),
				definition.outputs() == null ? null : definition.outputs().stream().map(component -> substitute(component, substitution)).toList());
	}

	private static ComponentDefinitionTO substitute(ComponentDefinitionTO component, UnaryOperator<String> substitution) {
		return new ComponentDefinitionTO(component.name(), substitute(component.config(), substitution));
	}

	private static Map<String, String> substitute(Map<String, String> config, UnaryOperator<String> substitution) {
		if (config == null) {
			return null;
		}
		Map<String, String> result = new LinkedHashMap<>();
		config.forEach((key, value) -> result.put(key, substitution.apply(value)));
		return result;
	}

	private interface ValueVisitor {
		void visit(String location, String value);
	}

	/**
	 * Visits every value in which parameters may be used: name, description and every config value of input, adapter,
	 * transformers and outputs. Not component names or config keys.
	 */
	private static void forEachValue(PipelineConfigTO definition, ValueVisitor visitor) {
		visitor.visit("name", definition.name());
		visitor.visit("description", definition.description());
		if (definition.input() != null) {
			visitConfig("input.config", definition.input().getConfig(), visitor);
			definition.input().getAdapter()
					.ifPresent(adapter -> visitConfig("input.adapter.config", adapter.config(), visitor));
		}
		visitComponents("transformers", definition.transformers(), visitor);
		visitComponents("outputs", definition.outputs(), visitor);
	}

	private static void visitComponents(String prefix, List<ComponentDefinitionTO> components, ValueVisitor visitor) {
		if (components == null) {
			return;
		}
		for (int i = 0; i < components.size(); i++) {
			visitConfig("%s.%d.config".formatted(prefix, i), components.get(i).config(), visitor);
		}
	}

	private static void visitConfig(String prefix, Map<String, String> config, ValueVisitor visitor) {
		if (config != null) {
			config.forEach((key, value) -> visitor.visit(prefix + "." + key, value));
		}
	}
}
