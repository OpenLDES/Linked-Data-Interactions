package org.openldes.ldio.config;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;
import org.openldes.ldio.connector.PropertyType;

/**
 * Connection and authentication properties shared by {@code Ldio:KafkaIn} and {@code Ldio:KafkaOut}.
 * <p>
 * {@code sasl-jaas-user} and {@code sasl-jaas-password} are only required with {@code SASL_SSL_PLAIN}: the connectors
 * check that themselves, as the annotations can't express conditional requirements.
 */
@LdioPropertyGroup(
		id = "kafka-connection",
		description = "Connection to the Kafka broker",
		properties = {
				@LdioProperty(name = KafkaInConfigKeys.BOOTSTRAP_SERVERS, required = true,
						description = "Comma separated list of uris of the bootstrap servers",
						example = "localhost:9012",
						supportedValues = "url"),
				@LdioProperty(name = KafkaInConfigKeys.SECURITY_PROTOCOL, type = PropertyType.ENUM,
						description = "Security protocol to be used to connect to the kafka broker",
						defaultValue = "NO_AUTH",
						example = "SASL_SSL_PLAIN",
						allowedValues = {"NO_AUTH", "SASL_SSL_PLAIN"}),
				@LdioProperty(name = KafkaInConfigKeys.SASL_JAAS_USER,
						description = "Username used in the security protocol. Required for SASL_SSL_PLAIN",
						example = "client"),
				@LdioProperty(name = KafkaInConfigKeys.SASL_JAAS_PASSWORD, sensitive = true,
						description = "Password used in the security protocol. Required for SASL_SSL_PLAIN",
						example = "secret")
		})
public final class KafkaConnectionPropertyGroup {
	private KafkaConnectionPropertyGroup() {
	}
}
