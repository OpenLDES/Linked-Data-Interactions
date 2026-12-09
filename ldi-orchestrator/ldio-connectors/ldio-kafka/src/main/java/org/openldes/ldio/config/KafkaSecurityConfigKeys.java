package org.openldes.ldio.config;

/**
 * Configuration keys related to authentication against the Kafka broker, shared by Kafka In and Kafka Out.
 */
public final class KafkaSecurityConfigKeys {

	private KafkaSecurityConfigKeys() {
	}

	public static final String SECURITY_PROTOCOL = "security-protocol";

	public static final String SASL_JAAS_USER = "sasl-jaas-user";
	public static final String SASL_JAAS_PASSWORD = "sasl-jaas-password";

	public static final String ENTRA_TENANT_ID = "entra-tenant-id";
	public static final String ENTRA_CLIENT_ID = "entra-client-id";
	public static final String ENTRA_CLIENT_SECRET = "entra-client-secret";
	public static final String ENTRA_SCOPE = "entra-scope";
	public static final String ENTRA_AUTHORITY_HOST = "entra-authority-host";

}
