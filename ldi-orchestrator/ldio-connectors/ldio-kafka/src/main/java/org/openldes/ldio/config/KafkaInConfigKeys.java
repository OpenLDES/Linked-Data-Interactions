package org.openldes.ldio.config;

public class KafkaInConfigKeys {

	private KafkaInConfigKeys() {
	}

	public static final String TOPICS = "topics";
	public static final String BOOTSTRAP_SERVERS = "bootstrap-servers";
	public static final String CONTENT_TYPE = "content-type";
	public static final String GROUP_ID = "group-id";
	public static final String AUTO_OFFSET_RESET = "auto-offset-reset";
	public static final String SECURITY_PROTOCOL = KafkaSecurityConfigKeys.SECURITY_PROTOCOL;

	public static final String SASL_JAAS_USER = KafkaSecurityConfigKeys.SASL_JAAS_USER;
	public static final String SASL_JAAS_PASSWORD = KafkaSecurityConfigKeys.SASL_JAAS_PASSWORD;

	public static final String ENTRA_TENANT_ID = KafkaSecurityConfigKeys.ENTRA_TENANT_ID;
	public static final String ENTRA_CLIENT_ID = KafkaSecurityConfigKeys.ENTRA_CLIENT_ID;
	public static final String ENTRA_CLIENT_SECRET = KafkaSecurityConfigKeys.ENTRA_CLIENT_SECRET;

}
