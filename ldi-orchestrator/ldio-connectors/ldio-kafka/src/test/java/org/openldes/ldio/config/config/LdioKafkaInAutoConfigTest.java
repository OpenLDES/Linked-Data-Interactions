package org.openldes.ldio.config.config;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.identity.ClientSecretCredential;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.azure.identity.DefaultAzureCredential;
import com.azure.identity.DefaultAzureCredentialBuilder;
import org.openldes.ldio.auth.KafkaAuthStrategy;
import org.openldes.ldio.config.KafkaInConfigKeys;
import org.openldes.ldio.config.LdioKafkaInAutoConfig;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.test.rule.EmbeddedKafkaRule;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.openldes.ldio.LdioKafkaIn.NAME;
import static org.openldes.ldio.pipeline.OrchestratorConfig.ORCHESTRATOR_NAME;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LdioKafkaInAutoConfigTest {

	private final ApplicationEventPublisher applicationEventPublisher = mock(ApplicationEventPublisher.class);
	private static final String TOPIC = "TopicName";
	public static EmbeddedKafkaRule embeddedKafka = new EmbeddedKafkaRule(1, true, TOPIC);

	@Test
	void shouldThrowExceptionWhenInvalidAuthConfig() {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();
		config.put(KafkaInConfigKeys.SECURITY_PROTOCOL, "Fantasy protocol");
		ComponentProperties componentProperties = new ComponentProperties("pipelineName", NAME, config);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, componentProperties));

		assertEquals("java.lang.IllegalArgumentException: Invalid 'security-protocol', " +
				"the supported protocols are: [NO_AUTH, SASL_SSL_PLAIN, SASL_SSL_ENTRA]", exception.getMessage());
	}

	@Test
	void shouldNotThrowExceptionWhenNoAuthConfig() {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();

		assertDoesNotThrow(
				() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, new ComponentProperties("pipelineName", NAME, config)));
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslPlain() {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();
		config.put(KafkaInConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_PLAIN.name());
		config.put(KafkaInConfigKeys.SASL_JAAS_USER, "user");
		config.put(KafkaInConfigKeys.SASL_JAAS_PASSWORD, "secret");

		assertDoesNotThrow(
				() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, new ComponentProperties("pipelineName", NAME, config)));
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslEntraWithServicePrincipal() {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();
		config.put(KafkaInConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());
		config.put(KafkaInConfigKeys.ENTRA_TENANT_ID, "tenant");
		config.put(KafkaInConfigKeys.ENTRA_CLIENT_ID, "client");
		config.put(KafkaInConfigKeys.ENTRA_CLIENT_SECRET, "secret");

		// the consumer logs in on creation: stub the Entra credential to avoid calling Entra ID
		var credential = fakeCredential(ClientSecretCredential.class);
		try (var builders = mockConstruction(ClientSecretCredentialBuilder.class, withSettings().defaultAnswer(RETURNS_SELF),
				(builder, context) -> when(builder.build()).thenReturn(credential))) {
			assertDoesNotThrow(
					() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, new ComponentProperties("pipelineName", NAME, config)));
			assertEquals(1, builders.constructed().size());
		}
	}

	@Test
	void shouldNotThrowExceptionWhenSaslSslEntraWithManagedIdentity() {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();
		config.put(KafkaInConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());
		config.put(KafkaInConfigKeys.ENTRA_CLIENT_ID, "managed-identity-client-id");

		var credential = fakeCredential(DefaultAzureCredential.class);
		try (var builders = mockConstruction(DefaultAzureCredentialBuilder.class, withSettings().defaultAnswer(RETURNS_SELF),
				(builder, context) -> when(builder.build()).thenReturn(credential))) {
			assertDoesNotThrow(
					() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, new ComponentProperties("pipelineName", NAME, config)));
			assertEquals(1, builders.constructed().size());
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {KafkaInConfigKeys.ENTRA_TENANT_ID, KafkaInConfigKeys.ENTRA_CLIENT_ID})
	void shouldThrowExceptionWhenSaslSslEntraSecretWithoutTenantOrClientId(String missingProperty) {
		var configurator = new LdioKafkaInAutoConfig.LdioKafkaInConfigurator(ObservationRegistry.create());

		Map<String, String> config = getBasicConfig();
		config.put(KafkaInConfigKeys.SECURITY_PROTOCOL, KafkaAuthStrategy.SASL_SSL_ENTRA.name());
		config.put(KafkaInConfigKeys.ENTRA_TENANT_ID, "tenant");
		config.put(KafkaInConfigKeys.ENTRA_CLIENT_ID, "client");
		config.put(KafkaInConfigKeys.ENTRA_CLIENT_SECRET, "secret");
		config.remove(missingProperty);
		ComponentProperties componentProperties = new ComponentProperties("pipelineName", NAME, config);

		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> configurator.configure(content -> Stream.of(), null, applicationEventPublisher, componentProperties));

		assertEquals("Properties 'entra-tenant-id' and 'entra-client-id' are required when " +
				"'entra-client-secret' is configured", exception.getMessage());
	}

	private static <T extends TokenCredential> T fakeCredential(Class<T> type) {
		T credential = mock(type);
		when(credential.getTokenSync(any())).thenReturn(new AccessToken("token", OffsetDateTime.now().plusHours(1)));
		return credential;
	}

	private Map<String, String> getBasicConfig() {
		Map<String, String> config = new HashMap<>();
		config.put(KafkaInConfigKeys.BOOTSTRAP_SERVERS, embeddedKafka.getEmbeddedKafka().getBrokersAsString());
		config.put(KafkaInConfigKeys.TOPICS, TOPIC);
		config.put(ORCHESTRATOR_NAME, "orchestrator.name");
		return config;
	}

}
