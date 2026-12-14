package org.openldes.ldio.connector;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.groups.RdfWriterPropertyGroup;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConnectorDescriptorTest {

	@Test
	void readsDeclarationIncludingPropertyGroups() {
		ConnectorDescriptor descriptor = ConnectorDescriptor.of(ValidOut.class, "my.jar");

		assertThat(descriptor.name()).isEqualTo("Test:Out");
		assertThat(descriptor.type()).isEqualTo(ConnectorType.OUTPUT);
		assertThat(descriptor.description()).isEqualTo("Test output");
		assertThat(descriptor.declared()).isTrue();
		assertThat(descriptor.origin()).isEqualTo("my.jar");
		assertThat(descriptor.properties())
				.extracting(PropertyDescriptor::name)
				.containsExactly("endpoint", "mode", "rdf-writer.content-type", "rdf-writer.frame");

		PropertyDescriptor contentType = descriptor.properties().get(2);
		assertThat(contentType.group()).isEqualTo("rdf-writer");
		assertThat(contentType.defaultValue()).isEqualTo("text/turtle");
		assertThat(contentType.normalisedName()).isEqualTo("rdfwriter.contenttype");
	}

	@Test
	void inputAdapterUsageIsExposedThroughIsAdapterRequired() {
		assertThat(new ValidIn().isAdapterRequired()).isTrue();
		assertThat(ConnectorDescriptor.of(ValidIn.class, null).adapter()).isEqualTo(AdapterUsage.REQUIRED);
	}

	@Test
	void legacyDescriptorHasNoMetadata() {
		ConnectorDescriptor descriptor = ConnectorDescriptor.legacy("Legacy:Out", ConnectorType.OUTPUT, null);

		assertThat(descriptor.declared()).isFalse();
		assertThat(descriptor.properties()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"WrongType       | type TRANSFORMER requires implementing LdioTransformerConfigurator",
			"InputNoAdapter  | an input must declare adapter = REQUIRED or NONE",
			"OutputAdapter   | adapter can only be declared on an input",
			"DuplicateProp   | property \"MY_PROP\" is declared more than once",
			"EnumNoValues    | ENUM property \"mode\" needs allowedValues",
			"BadDefault      | default \"often\" of property \"retry\" is not a valid BOOLEAN",
			"BadGroup        | is not annotated with @LdioPropertyGroup"
	})
	void rejectsInconsistentDeclarations(String className, String expectedReason) throws ClassNotFoundException {
		Class<?> type = Class.forName(ConnectorDescriptorTest.class.getName() + "$" + className);

		assertThatThrownBy(() -> ConnectorDescriptor.of(type, null))
				.isInstanceOf(InvalidConnectorDeclarationException.class)
				.hasMessageContaining(expectedReason);
	}

	@Test
	void propertyTypesValidateValues() {
		assertThat(PropertyType.BOOLEAN.isValid("TRUE", List.of())).isTrue();
		assertThat(PropertyType.BOOLEAN.isValid("yes", List.of())).isFalse();
		assertThat(PropertyType.INTEGER.isValid("42", List.of())).isTrue();
		assertThat(PropertyType.INTEGER.isValid("4.2", List.of())).isFalse();
		assertThat(PropertyType.DURATION.isValid("PT30S", List.of())).isTrue();
		assertThat(PropertyType.DURATION.isValid("30s", List.of())).isFalse();
		assertThat(PropertyType.URI.isValid("http://example.com/x", List.of())).isTrue();
		assertThat(PropertyType.URI.isValid("example.com/x", List.of())).isFalse();
		assertThat(PropertyType.ENUM.isValid("api_key", List.of("API_KEY", "NONE"))).isTrue();
		assertThat(PropertyType.ENUM.isValid("BASIC", List.of("API_KEY", "NONE"))).isFalse();
	}

	// --- test declarations ---

	@LdioConnector(name = "Test:Out", type = ConnectorType.OUTPUT, description = "Test output",
			properties = {
					@LdioProperty(name = "endpoint", type = PropertyType.URI, required = true, description = "Target"),
					@LdioProperty(name = "mode", type = PropertyType.ENUM, allowedValues = {"A", "B"}, defaultValue = "A", description = "Mode")
			},
			propertyGroups = RdfWriterPropertyGroup.class)
	static class ValidOut implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}

	@LdioConnector(name = "Test:In", type = ConnectorType.INPUT, adapter = AdapterUsage.REQUIRED)
	static class ValidIn implements LdioInputConfigurator {
		@Override
		public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher eventPublisher, ComponentProperties properties) {
			return null;
		}
	}

	@LdioConnector(name = "Test:WrongType", type = ConnectorType.TRANSFORMER)
	static class WrongType extends ValidOut {
	}

	@LdioConnector(name = "Test:InputNoAdapter", type = ConnectorType.INPUT)
	static class InputNoAdapter extends ValidIn {
	}

	@LdioConnector(name = "Test:OutputAdapter", type = ConnectorType.OUTPUT, adapter = AdapterUsage.NONE)
	static class OutputAdapter extends ValidOut {
	}

	@LdioConnector(name = "Test:DuplicateProp", type = ConnectorType.OUTPUT, properties = {
			@LdioProperty(name = "my-prop", description = "a"),
			@LdioProperty(name = "MY_PROP", description = "b")})
	static class DuplicateProp extends ValidOut {
	}

	@LdioConnector(name = "Test:EnumNoValues", type = ConnectorType.OUTPUT,
			properties = @LdioProperty(name = "mode", type = PropertyType.ENUM, description = "a"))
	static class EnumNoValues extends ValidOut {
	}

	@LdioConnector(name = "Test:BadDefault", type = ConnectorType.OUTPUT,
			properties = @LdioProperty(name = "retry", type = PropertyType.BOOLEAN, defaultValue = "often", description = "a"))
	static class BadDefault extends ValidOut {
	}

	@LdioConnector(name = "Test:BadGroup", type = ConnectorType.OUTPUT, propertyGroups = String.class)
	static class BadGroup extends ValidOut {
	}

	@LdioConnector(name = "Test:Transformer", type = ConnectorType.TRANSFORMER)
	static class ValidTransformer implements LdioTransformerConfigurator {
		@Override
		public LdioTransformer configure(ComponentProperties properties) {
			return null;
		}
	}
}
