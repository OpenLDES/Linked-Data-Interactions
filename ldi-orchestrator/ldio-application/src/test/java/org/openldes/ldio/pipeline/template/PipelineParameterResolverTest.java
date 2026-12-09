package org.openldes.ldio.pipeline.template;

import org.junit.jupiter.api.Test;
import org.openldes.ldio.pipeline.exception.PipelineParameterException;
import org.openldes.ldio.pipeline.web.dto.ComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.InputComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.list;

class PipelineParameterResolverTest {
	private final PipelineParameterResolver resolver = new PipelineParameterResolver();

	private static Map<String, String> parameters(String... keyValues) {
		Map<String, String> result = new LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) {
			result.put(keyValues[i], keyValues[i + 1]);
		}
		return result;
	}

	private static PipelineConfigTO definition(Map<String, String> parameters, String topics, String endpoint) {
		var adapter = new ComponentDefinitionTO("dummyAdapt", Map.of("context", "{{ldes-server}}/context"));
		var input = new InputComponentDefinitionTO("dummyIn", adapter, Map.of("topics", topics, "group-id", "ldio-{{customer}}"));
		var transformer = new ComponentDefinitionTO("dummyTransform", Map.of("query", "/ldio/queries/{{customer}}-mapping.rq"));
		var output = new ComponentDefinitionTO("dummyOut", Map.of("endpoint", endpoint));
		return new PipelineConfigTO("members-{{customer}}", "Member versions for {{customer}}", parameters,
				input, List.of(transformer), List.of(output));
	}

	private static PipelineConfigTO customerMembers() {
		return definition(parameters("customer", null, "ldes-server", "http://ldes-server:8080"),
				"members.{{customer}}", "{{ldes-server}}/{{customer}}-members");
	}

	@Test
	void resolvesEveryValueWithGivenValuesAndDefaults() {
		var resolved = resolver.resolve(customerMembers(), Map.of("customer", "acme"));

		assertThat(resolved.name()).isEqualTo("members-acme");
		assertThat(resolved.description()).isEqualTo("Member versions for acme");
		assertThat(resolved.parameters()).isEmpty();
		assertThat(resolved.input().getName()).isEqualTo("dummyIn");
		assertThat(resolved.input().getConfig())
				.containsEntry("topics", "members.acme")
				.containsEntry("group-id", "ldio-acme");
		assertThat(resolved.input().getAdapter().orElseThrow().config())
				.containsEntry("context", "http://ldes-server:8080/context");
		assertThat(resolved.transformers().getFirst().config())
				.containsEntry("query", "/ldio/queries/acme-mapping.rq");
		assertThat(resolved.outputs().getFirst().config())
				.containsEntry("endpoint", "http://ldes-server:8080/acme-members");
	}

	@Test
	void givenValueOverridesDefault() {
		var resolved = resolver.resolve(customerMembers(),
				Map.of("customer", "globex", "ldes-server", "http://ldes-server-eu:8080"));

		assertThat(resolved.outputs().getFirst().config())
				.containsEntry("endpoint", "http://ldes-server-eu:8080/globex-members");
	}

	@Test
	void valuesAreInsertedAsIs() {
		var resolved = resolver.resolve(customerMembers(), Map.of("customer", "$1 {{ldes-server}} \\"));

		assertThat(resolved.input().getConfig()).containsEntry("topics", "members.$1 {{ldes-server}} \\");
	}

	@Test
	void reportsAllMissingAndUnknownValuesAtOnce() {
		var definition = definition(parameters("customer", null, "ldes-server", ""), "{{customer}}", "{{ldes-server}}");

		assertThatThrownBy(() -> resolver.resolve(definition, Map.of("custmer", "acme")))
				.isInstanceOf(PipelineParameterException.class)
				.extracting("problems", list(String.class))
				.containsExactlyInAnyOrder(
						"unknown parameter \"custmer\"",
						"missing value for required parameter \"customer\"",
						"missing value for required parameter \"ldes-server\"");
	}

	@Test
	void rejectsUndeclaredParameter() {
		var definition = definition(parameters("customer", null), "members.{{customer}}", "{{ldes-server}}/x");

		assertThatThrownBy(() -> resolver.validateDefinition(definition))
				.isInstanceOf(PipelineParameterException.class)
				.hasMessageContaining("parameter \"ldes-server\" is used but not declared");
	}

	@Test
	void rejectsMalformedPlaceholderAndSuggestsEscape() {
		var definition = definition(parameters("customer", null, "ldes-server", "x"), "{{ customer }}", "{{ldes-server}}");

		assertThatThrownBy(() -> resolver.validateDefinition(definition))
				.isInstanceOf(PipelineParameterException.class)
				.hasMessageContaining("input.config.topics")
				.hasMessageContaining("\\{{");
	}

	@Test
	void rejectsInvalidParameterName() {
		var definition = definition(parameters("customer", null, "ldes-server", "x", "bad name", "x"),
				"{{customer}}", "{{ldes-server}}");

		assertThatThrownBy(() -> resolver.validateDefinition(definition))
				.isInstanceOf(PipelineParameterException.class)
				.hasMessageContaining("parameter name \"bad name\"");
	}

	@Test
	void warnsForUnusedParameter() {
		var definition = definition(parameters("customer", null, "ldes-server", "x", "unused", "x"),
				"{{customer}}", "{{ldes-server}}");

		assertThat(resolver.validateDefinition(definition))
				.singleElement().asString().contains("\"unused\"");
	}

	@Test
	void escapedBracesBecomeLiteral() {
		var definition = definition(parameters("customer", null, "ldes-server", "x"),
				"\\{{literal}} {{customer}}", "{{ldes-server}}");

		var resolved = resolver.resolve(definition, Map.of("customer", "acme"));

		assertThat(resolved.input().getConfig()).containsEntry("topics", "{{literal}} acme");
	}

	@Test
	void staticDefinitionIsReturnedUnchanged() {
		var input = new InputComponentDefinitionTO("dummyIn", null, Map.of("topics", "members"));
		var definition = new PipelineConfigTO("static", "", input, List.of(), List.of(new ComponentDefinitionTO("dummyOut", Map.of())));

		assertThat(resolver.isStatic(definition)).isTrue();
		assertThat(resolver.resolve(definition, Map.of())).isSameAs(definition);
	}

	@Test
	void staticDefinitionRejectsValues() {
		var input = new InputComponentDefinitionTO("dummyIn", null, Map.of());
		var definition = new PipelineConfigTO("static", "", input, List.of(), List.of(new ComponentDefinitionTO("dummyOut", Map.of())));

		assertThatThrownBy(() -> resolver.resolve(definition, Map.of("customer", "acme")))
				.isInstanceOf(PipelineParameterException.class)
				.hasMessageContaining("unknown parameter \"customer\"");
	}

	@Test
	void literalBracesWithoutParametersAreRejected() {
		var input = new InputComponentDefinitionTO("dummyIn", null, Map.of("query", "SELECT {{ ?s ?p ?o }}"));
		var definition = new PipelineConfigTO("static", "", input, List.of(), List.of(new ComponentDefinitionTO("dummyOut", Map.of())));

		assertThatThrownBy(() -> resolver.resolve(definition, Map.of()))
				.isInstanceOf(PipelineParameterException.class)
				.hasMessageContaining("input.config.query");
	}
}
