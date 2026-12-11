package org.openldes.ldio.config;

public final class KafkaOutConfigKeys {

	private KafkaOutConfigKeys() {
	}

	public static final String TOPIC = "topic";
	public static final String BOOTSTRAP_SERVERS = "bootstrap-servers";
	public static final String CONTENT_TYPE = "content-type";
	public static final String KEY_PROPERTY_PATH = "key-property-path";
	public static final String SECURITY_PROTOCOL = KafkaSecurityConfigKeys.SECURITY_PROTOCOL;

	public static final String SASL_JAAS_USER = KafkaSecurityConfigKeys.SASL_JAAS_USER;
	public static final String SASL_JAAS_PASSWORD = KafkaSecurityConfigKeys.SASL_JAAS_PASSWORD;

	public static final String ENTRA_TENANT_ID = KafkaSecurityConfigKeys.ENTRA_TENANT_ID;
	public static final String ENTRA_CLIENT_ID = KafkaSecurityConfigKeys.ENTRA_CLIENT_ID;
	public static final String ENTRA_CLIENT_SECRET = KafkaSecurityConfigKeys.ENTRA_CLIENT_SECRET;

}
