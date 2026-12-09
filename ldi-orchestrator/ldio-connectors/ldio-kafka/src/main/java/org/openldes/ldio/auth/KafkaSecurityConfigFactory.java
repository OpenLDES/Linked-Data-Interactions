package org.openldes.ldio.auth;

import org.openldes.ldio.exceptions.SecurityProtocolNotSupportedException;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.util.Map;

import static org.openldes.ldio.config.KafkaSecurityConfigKeys.*;

/**
 * Translates the LDIO security configuration of a Kafka component into Kafka client properties.
 */
public final class KafkaSecurityConfigFactory {

	private KafkaSecurityConfigFactory() {
	}

	public static Map<String, Object> create(ComponentProperties config, String bootstrapServers) {
		final KafkaAuthStrategy authStrategy = KafkaAuthStrategy
				.from(config.getOptionalProperty(SECURITY_PROTOCOL).orElse(KafkaAuthStrategy.NO_AUTH.name()))
				.orElseThrow(() -> new SecurityProtocolNotSupportedException(SECURITY_PROTOCOL));

		return switch (authStrategy) {
			case NO_AUTH -> Map.of();
			case SASL_SSL_PLAIN -> new SaslSslPlainConfigProvider().createSaslSslPlainConfig(
					config.getProperty(SASL_JAAS_USER),
					config.getProperty(SASL_JAAS_PASSWORD));
			case SASL_SSL_ENTRA -> createEntraConfig(config, bootstrapServers);
		};
	}

	private static Map<String, Object> createEntraConfig(ComponentProperties config, String bootstrapServers) {
		final String tenantId = getNonBlank(config, ENTRA_TENANT_ID);
		final String clientId = getNonBlank(config, ENTRA_CLIENT_ID);
		final String clientSecret = getNonBlank(config, ENTRA_CLIENT_SECRET);
		if (clientSecret != null && (tenantId == null || clientId == null)) {
			throw new IllegalArgumentException("Properties '%s' and '%s' are required when '%s' is configured"
					.formatted(ENTRA_TENANT_ID, ENTRA_CLIENT_ID, ENTRA_CLIENT_SECRET));
		}
		final EntraIdSettings settings = new EntraIdSettings(tenantId, clientId, clientSecret,
				getNonBlank(config, ENTRA_SCOPE), getNonBlank(config, ENTRA_AUTHORITY_HOST));
		return new SaslSslEntraConfigProvider().createSaslSslEntraConfig(bootstrapServers, settings);
	}

	private static String getNonBlank(ComponentProperties config, String key) {
		return config.getOptionalProperty(key).filter(value -> !value.isBlank()).orElse(null);
	}

}
