package org.openldes.ldio.config.auth;

import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.config.types.Password;
import org.apache.kafka.common.security.JaasContext;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openldes.ldio.auth.EntraIdOAuthBearerLoginCallbackHandler;
import org.openldes.ldio.auth.EntraIdSettings;
import org.openldes.ldio.auth.SaslSslEntraConfigProvider;

import javax.security.auth.login.AppConfigurationEntry;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaslSslEntraConfigProviderTest {

	private final SaslSslEntraConfigProvider provider = new SaslSslEntraConfigProvider();

	@Test
	void shouldCreateOAuthBearerConfigWithAllOptions() {
		Map<String, Object> config = provider.createSaslSslEntraConfig("my-ns.servicebus.windows.net:9093",
				new EntraIdSettings("tenant", "client", "se\"cr\\et", null, "https://login.microsoftonline.us/"));

		assertThat(config)
				.containsEntry(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "SASL_SSL")
				.containsEntry(SaslConfigs.SASL_MECHANISM, "OAUTHBEARER")
				.containsEntry(SaslConfigs.SASL_LOGIN_CALLBACK_HANDLER_CLASS, EntraIdOAuthBearerLoginCallbackHandler.class);

		Map<String, Object> options = parseJaasOptions((String) config.get(SaslConfigs.SASL_JAAS_CONFIG));
		assertThat(options)
				.containsEntry("scope", "https://my-ns.servicebus.windows.net/.default")
				.containsEntry("tenantId", "tenant")
				.containsEntry("clientId", "client")
				.containsEntry("clientSecret", "se\"cr\\et")
				.containsEntry("authorityHost", "https://login.microsoftonline.us/");
	}

	@Test
	void shouldOnlyIncludeScopeWhenNoCredentialsProvided() {
		Map<String, Object> config = provider.createSaslSslEntraConfig("my-ns.servicebus.windows.net:9093",
				new EntraIdSettings(null, "", null, "api://custom/.default", null));

		Map<String, Object> options = parseJaasOptions((String) config.get(SaslConfigs.SASL_JAAS_CONFIG));
		assertThat(options).containsOnlyKeys("scope").containsEntry("scope", "api://custom/.default");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"my-ns.servicebus.windows.net:9093|https://my-ns.servicebus.windows.net/.default",
			"SASL_SSL://my-ns.servicebus.windows.net:9093|https://my-ns.servicebus.windows.net/.default",
			"my-ns.servicebus.windows.net:9093, other.servicebus.windows.net:9093|https://my-ns.servicebus.windows.net/.default",
			"my-ns.servicebus.windows.net|https://my-ns.servicebus.windows.net/.default"
	})
	void shouldDeriveScopeFromFirstBootstrapServer(String bootstrapServers, String expectedScope) {
		Map<String, Object> config = provider.createSaslSslEntraConfig(bootstrapServers, new EntraIdSettings(null, null, null, null, null));

		assertThat(parseJaasOptions((String) config.get(SaslConfigs.SASL_JAAS_CONFIG)))
				.containsEntry("scope", expectedScope);
	}

	@Test
	void shouldFailWhenScopeCannotBeDerived() {
		assertThatThrownBy(() -> provider.createSaslSslEntraConfig(" ", new EntraIdSettings(null, null, null, null, null)))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> parseJaasOptions(String jaasConfig) {
		List<AppConfigurationEntry> entries = JaasContext
				.loadClientContext(Map.of(SaslConfigs.SASL_JAAS_CONFIG, new Password(jaasConfig)))
				.configurationEntries();
		assertThat(entries).hasSize(1);
		assertThat(entries.getFirst().getLoginModuleName()).isEqualTo(OAuthBearerLoginModule.class.getName());
		return (Map<String, Object>) entries.getFirst().getOptions();
	}

}
