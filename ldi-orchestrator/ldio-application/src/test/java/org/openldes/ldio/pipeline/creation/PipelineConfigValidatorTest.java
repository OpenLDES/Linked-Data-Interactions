package org.openldes.ldio.pipeline.creation;

import org.junit.jupiter.api.Test;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioConnectorRegistry;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.openldes.ldio.pipeline.exception.PipelineValidationException;
import org.openldes.ldio.pipeline.web.dto.ComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.InputComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PipelineConfigValidatorTest {
	private final PipelineConfigValidator validator = new PipelineConfigValidator(registry());

	@Test
	void validConfigPassesAndDefaultsAreApplied() {
		PipelineConfig config = pipeline(Map.of("endpoint", "http://example.com/out"));

		assertThatNoException().isThrownBy(() -> validator.validate(config));

		Map<String, String> outputConfig = config.getOutputs().get(0).getConfigMap();
		assertThat(outputConfig).containsEntry("continueonfail", "true");
		assertThat(outputConfig).doesNotContainKey("token");
	}

	@Test
	void configuredValuesAreNotOverwrittenByDefaults() {
		PipelineConfig config = pipeline(Map.of("endpoint", "http://example.com/out", "continue-on-fail", "false"));

		validator.validate(config);

		assertThat(config.getOutputs().get(0).getConfigMap()).containsEntry("continueonfail", "false");
	}

	@Test
	void allErrorsAreReportedTogether() {
		PipelineConfig config = pipeline(Map.of("continueOnFail", "maybe", "token", "s3cr3t-but-not-an-int"));

		assertThatThrownBy(() -> validator.validate(config))
				.isInstanceOf(PipelineValidationException.class)
				.hasMessage("""
						Pipeline "my-pipeline": invalid configuration:
						 - Test:Out: missing required property "endpoint"
						 - Test:Out: property "continueOnFail" has value "maybe", expected true or false
						 - Test:Out: property "token" has value <hidden>, expected an integer""");
	}

	@Test
	void unknownPropertiesAndListsAreNotErrors() {
		Map<String, String> outputConfig = new HashMap<>(Map.of(
				"endpoint", "http://example.com/out",
				"endpiont", "typo",
				"headers.0.key", "a",
				"headers.0.value", "b",
				"debug", "true"));

		assertThatNoException().isThrownBy(() -> validator.validate(pipeline(outputConfig)));
	}

	@Test
	void unknownComponentIsAnInvalidComponent() {
		PipelineConfig config = new PipelineConfigTO("my-pipeline", "",
				new InputComponentDefinitionTO("Test:In", new ComponentDefinitionTO("Nope:Adapter", Map.of()), Map.of()),
				List.of(), List.of()).toPipelineConfig();

		assertThatThrownBy(() -> validator.validate(config))
				.isInstanceOf(InvalidComponentException.class)
				.hasMessageContaining("Nope:Adapter");
	}

	@Test
	void legacyConnectorsAreNotValidated() {
		PipelineConfig config = new PipelineConfigTO("my-pipeline", "",
				new InputComponentDefinitionTO("Test:In", null, Map.of()), List.of(),
				List.of(new ComponentDefinitionTO("Legacy:Out", Map.of("anything", "goes")))).toPipelineConfig();

		assertThatNoException().isThrownBy(() -> validator.validate(config));
	}

	private static PipelineConfig pipeline(Map<String, String> outputConfig) {
		return new PipelineConfigTO("my-pipeline", "",
				new InputComponentDefinitionTO("Test:In", null, Map.of()), List.of(),
				List.of(new ComponentDefinitionTO("Test:Out", outputConfig))).toPipelineConfig();
	}

	private static LdioConnectorRegistry registry() {
		DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
		beanFactory.registerSingleton("in", new TestIn());
		beanFactory.registerSingleton("out", new TestOut());
		beanFactory.registerSingleton("Legacy:Out", (LdioOutputConfigurator) properties -> null);
		return new LdioConnectorRegistry(beanFactory);
	}

	@LdioConnector(name = "Test:In", type = ConnectorType.INPUT, adapter = AdapterUsage.NONE)
	static class TestIn implements LdioInputConfigurator {
		@Override
		public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher eventPublisher, ComponentProperties properties) {
			return null;
		}
	}

	@LdioConnector(name = "Test:Out", type = ConnectorType.OUTPUT, properties = {
			@LdioProperty(name = "endpoint", type = PropertyType.URI, required = true, description = "Target"),
			@LdioProperty(name = "continueOnFail", type = PropertyType.BOOLEAN, defaultValue = "true", description = "Continue"),
			@LdioProperty(name = "token", type = PropertyType.INTEGER, sensitive = true, description = "Secret"),
			@LdioProperty(name = "headers", type = PropertyType.LIST, description = "Headers")
	})
	static class TestOut implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}
}
