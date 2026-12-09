package org.openldes.ldio.config.auth;

import org.apache.kafka.common.config.SaslConfigs;
import org.junit.jupiter.api.Test;
import org.openldes.ldio.auth.KafkaSecurityConfigFactory;
import org.openldes.ldio.exceptions.SecurityProtocolNotSupportedException;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KafkaSecurityConfigFactoryTest {

	private static final String BOOTSTRAP = "my-ns.servicebus.windows.net:9093";

	@Test
	void shouldReturnNoPropertiesWithoutSecurityProtocol() {
		assertThat(KafkaSecurityConfigFactory.create(properties(Map.of()), BOOTSTRAP)).isEmpty();
	}

	@Test
	void shouldCreatePlainConfig() {
		var config = properties(Map.of("security-protocol", "SASL_SSL_PLAIN",
				"sasl-jaas-user", "user", "sasl-jaas-password", "pwd"));

		assertThat(KafkaSecurityConfigFactory.create(config, BOOTSTRAP))
				.containsEntry(SaslConfigs.SASL_MECHANISM, "PLAIN");
	}

	@Test
	void shouldCreateEntraConfig() {
		var config = properties(Map.of("security-protocol", "sasl_ssl_entra",
				"entra-tenant-id", "tenant", "entra-client-id", "client", "entra-client-secret", "secret"));

		Map<String, Object> result = KafkaSecurityConfigFactory.create(config, BOOTSTRAP);

		assertThat(result).containsEntry(SaslConfigs.SASL_MECHANISM, "OAUTHBEARER");
		assertThat((String) result.get(SaslConfigs.SASL_JAAS_CONFIG))
				.contains("scope=\"https://my-ns.servicebus.windows.net/.default\"")
				.contains("tenantId=\"tenant\"")
				.contains("clientId=\"client\"")
				.contains("clientSecret=\"secret\"");
	}

	@Test
	void shouldRejectUnknownSecurityProtocol() {
		var config = properties(Map.of("security-protocol", "KERBEROS"));

		assertThatThrownBy(() -> KafkaSecurityConfigFactory.create(config, BOOTSTRAP))
				.isInstanceOf(SecurityProtocolNotSupportedException.class);
	}

	private static ComponentProperties properties(Map<String, String> config) {
		return new ComponentProperties("pipeline", "kafka", config);
	}

}
