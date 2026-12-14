package org.openldes.ldio.connector;

import org.junit.jupiter.api.Test;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.pipeline.creation.LdioConfigurator;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LdioConnectorRegistryTest {

	@Test
	void registersAnnotatedConnectorsByDeclaredNameAndLegacyBeansByBeanName() {
		LdioConnectorRegistry registry = registry(
				"someBeanName", new AnnotatedOut(),
				"Legacy:Out", new LegacyOut(),
				"Legacy:Generic", new LegacyGeneric());

		assertThat(registry.find("Test:AnnotatedOut")).hasValueSatisfying(connector -> {
			assertThat(connector.descriptor().declared()).isTrue();
			assertThat(connector.configurator()).isInstanceOf(AnnotatedOut.class);
		});
		assertThat(registry.find("someBeanName")).isEmpty();
		assertThat(registry.find("Legacy:Out")).hasValueSatisfying(connector -> {
			assertThat(connector.descriptor().declared()).isFalse();
			assertThat(connector.descriptor().type()).isEqualTo(ConnectorType.OUTPUT);
		});
		assertThat(registry.find("Legacy:Generic"))
				.hasValueSatisfying(connector -> assertThat(connector.descriptor().type()).isNull());
		assertThat(registry.names(ConnectorType.OUTPUT)).containsExactly("Legacy:Out", "Test:AnnotatedOut");
	}

	@Test
	void configuratorOfWrongKindOrUnknownNameIsAnInvalidComponent() {
		LdioConnectorRegistry registry = registry("out", new AnnotatedOut());

		assertThat(registry.configurator("p", "Test:AnnotatedOut", LdioOutputConfigurator.class)).isInstanceOf(AnnotatedOut.class);
		assertThatThrownBy(() -> registry.configurator("p", "Test:AnnotatedOut", LdioTransformerConfigurator.class))
				.isInstanceOf(InvalidComponentException.class)
				.hasMessageContaining("Invalid LDIO component in \"Test:AnnotatedOut\"");
		assertThatThrownBy(() -> registry.configurator("p", "Nope", LdioConfigurator.class))
				.isInstanceOf(InvalidComponentException.class);
	}

	@Test
	void duplicateNamesStopStartup() {
		LdioConnectorRegistry registry = registry(
				"a", new AnnotatedOut(),
				"Test:AnnotatedOut", new LegacyOut());

		assertThatThrownBy(registry::afterSingletonsInstantiated)
				.isInstanceOf(InvalidConnectorDeclarationException.class)
				.hasMessageContaining("Two LDIO connectors are named \"Test:AnnotatedOut\"");
	}

	@Test
	void originIsTheFileNameOfTheJarOrDirectory() {
		assertThat(LdioConnectorRegistry.origin(org.junit.jupiter.api.Test.class)).endsWith(".jar");
		assertThat(LdioConnectorRegistry.origin(String.class)).isNull();
	}

	private static LdioConnectorRegistry registry(Object... namesAndBeans) {
		DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
		for (int i = 0; i < namesAndBeans.length; i += 2) {
			beanFactory.registerSingleton((String) namesAndBeans[i], namesAndBeans[i + 1]);
		}
		return new LdioConnectorRegistry(beanFactory);
	}

	@LdioConnector(name = "Test:AnnotatedOut", type = ConnectorType.OUTPUT)
	static class AnnotatedOut implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}

	static class LegacyOut implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}

	static class LegacyGeneric implements LdioConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}
}
