package org.openldes.ldio.config.config;

import org.openldes.ldio.auth.KafkaAuthStrategy;
import org.openldes.ldio.config.KafkaOutConfigKeys;
import org.openldes.ldio.config.LdioKafkaOutAutoConfig;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.openldes.ldio.LdioKafkaOut.NAME;
import static org.openldes.ldio.pipeline.OrchestratorConfig.ORCHESTRATOR_NAME;
import static org.junit.jupiter.api.Assertions.*;

class LdioKafkaOutAutoConfigTest {

	@Test
	void shouldThrowExceptionWhenInvalidAuthConfig() {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();
		config.put(KafkaOutConfigKeys.SECURITY_PROTOCOL, "Fantasy protocol");
		ComponentProperties componentProperties = new ComponentProperties("pipelineName", NAME, config);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> configurator.configure(componentProperties));

		assertEquals("java.lang.IllegalArgumentException: Invalid 'security-protocol', " +
				"the supported protocols are: [NO_AUTH, SASL_SSL_PLAIN, SASL_SSL_ENTRA]", exception.getMessage());
	}

	@Test
	void shouldNotThrowExceptionWhenNoAuthConfig() {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();

		assertDoesNotThrow(() -> configurator.configure(new ComponentProperties("pipelineName", NAME, config)));
	}

	private Map<String, String> getBasicConfig() {
		Map<String, String> config = new HashMap<>();
		config.put(KafkaOutConfigKeys.BOOTSTRAP_SERVERS, "servers");
		config.put(KafkaOutConfigKeys.TOPIC, "topic1");
		config.put(ORCHESTRATOR_NAME, "orchestrator.name");
		return config;
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslPlain() {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();
		config.put(KafkaOutConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_PLAIN.name());
		config.put(KafkaOutConfigKeys.SASL_JAAS_USER, "user");
		config.put(KafkaOutConfigKeys.SASL_JAAS_PASSWORD, "secret");

		assertDoesNotThrow(() -> configurator.configure(new ComponentProperties("pipelineName", NAME, config)));
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslEntraWithServicePrincipal() {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();
		config.put(KafkaOutConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());
		config.put(KafkaOutConfigKeys.ENTRA_TENANT_ID, "tenant");
		config.put(KafkaOutConfigKeys.ENTRA_CLIENT_ID, "client");
		config.put(KafkaOutConfigKeys.ENTRA_CLIENT_SECRET, "secret");

		assertDoesNotThrow(() -> configurator.configure(new ComponentProperties("pipelineName", NAME, config)));
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslEntraWithManagedIdentity() {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();
		config.put(KafkaOutConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());

		assertDoesNotThrow(() -> configurator.configure(new ComponentProperties("pipelineName", NAME, config)));
	}

	@ParameterizedTest
	@ValueSource(strings = {KafkaOutConfigKeys.ENTRA_TENANT_ID, KafkaOutConfigKeys.ENTRA_CLIENT_ID})
	void shouldThrowExceptionWhenSaslSslEntraSecretWithoutTenantOrClientId(String missingProperty) {
		var configurator = new LdioKafkaOutAutoConfig().ldiKafkaOutConfigurator();

		Map<String, String> config = getBasicConfig();
		config.put(KafkaOutConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());
		config.put(KafkaOutConfigKeys.ENTRA_TENANT_ID, "tenant");
		config.put(KafkaOutConfigKeys.ENTRA_CLIENT_ID, "client");
		config.put(KafkaOutConfigKeys.ENTRA_CLIENT_SECRET, "secret");
		config.remove(missingProperty);
		ComponentProperties componentProperties = new ComponentProperties("pipelineName", NAME, config);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> configurator.configure(componentProperties));

		assertEquals("Properties 'entra-tenant-id' and 'entra-client-id' are required when " +
				"'entra-client-secret' is configured", exception.getMessage());
	}

}