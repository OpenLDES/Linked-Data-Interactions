package org.openldes.ldio.auth;

import org.apache.commons.lang3.StringUtils;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule;

import java.util.HashMap;
import java.util.Map;

import static org.openldes.ldio.auth.EntraIdOAuthBearerLoginCallbackHandler.*;

/**
 * Creates the Kafka client properties to authenticate with Microsoft Entra ID (SASL/OAUTHBEARER over SSL),
 * as supported by the Kafka endpoint of Azure Event Hubs.
 */
public class SaslSslEntraConfigProvider {

	private static final String SASL_SSL = "SASL_SSL";

	/**
	 * @param bootstrapServers comma separated list of bootstrap servers, used to derive the default scope
	 * @param settings         the Entra ID settings, all optional
	 */
	public Map<String, Object> createSaslSslEntraConfig(String bootstrapServers, EntraIdSettings settings) {
		final Map<String, String> options = new HashMap<>();
		options.put(SCOPE_OPTION, StringUtils.isNotBlank(settings.scope()) ? settings.scope() : defaultScope(bootstrapServers));
		putIfNotBlank(options, TENANT_ID_OPTION, settings.tenantId());
		putIfNotBlank(options, CLIENT_ID_OPTION, settings.clientId());
		putIfNotBlank(options, CLIENT_SECRET_OPTION, settings.clientSecret());
		putIfNotBlank(options, AUTHORITY_HOST_OPTION, settings.authorityHost());

		final Map<String, Object> properties = new HashMap<>();
		properties.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, SASL_SSL);
		properties.put(SaslConfigs.SASL_MECHANISM, OAuthBearerLoginModule.OAUTHBEARER_MECHANISM);
		properties.put(SaslConfigs.SASL_JAAS_CONFIG, toJaasConfig(options));
		properties.put(SaslConfigs.SASL_LOGIN_CALLBACK_HANDLER_CLASS, EntraIdOAuthBearerLoginCallbackHandler.class);
		return properties;
	}

	static String defaultScope(String bootstrapServers) {
		if (StringUtils.isBlank(bootstrapServers)) {
			throw new IllegalArgumentException("Cannot derive Entra scope: no bootstrap servers configured");
		}
		String host = bootstrapServers.split(",")[0].trim();
		final int schemeSeparator = host.indexOf("://");
		if (schemeSeparator >= 0) {
			host = host.substring(schemeSeparator + 3);
		}
		final int portSeparator = host.lastIndexOf(':');
		if (portSeparator >= 0) {
			host = host.substring(0, portSeparator);
		}
		return "https://%s/.default".formatted(host);
	}

	private static String toJaasConfig(Map<String, String> options) {
		final StringBuilder jaas = new StringBuilder(OAuthBearerLoginModule.class.getName()).append(" required");
		options.entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.forEach(option -> jaas.append(' ').append(option.getKey())
						.append("=\"").append(escape(option.getValue())).append('"'));
		return jaas.append(';').toString();
	}

	private static String escape(String value) {
		return value.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	private static void putIfNotBlank(Map<String, String> options, String key, String value) {
		if (StringUtils.isNotBlank(value)) {
			options.put(key, value);
		}
	}

}
