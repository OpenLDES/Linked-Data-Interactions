package org.openldes.ldio.config;

import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.LdioLdesClientUrlSync;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.openldes.ldio.LdioLdesClientUrlSync.*;

@Configuration
public class LdioLdesClientUrlSyncAutoConfig {
	public static final String TARGET_PIPELINE = "target-pipeline";
	public static final String TARGET_BASE_URL = "target-base-url";
	public static final String REQUEST_TIMEOUT = "request-timeout";
	public static final String ADDED_TYPE = "added-type";
	public static final String REMOVED_TYPE = "removed-type";
	public static final String REFERENCE_PREDICATE = "reference-predicate";

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioOutputConfigurator ldioLdesClientUrlSyncConfigurator() {
		return new LdioLdesClientUrlSyncConfigurator();
	}

	public static class LdioLdesClientUrlSyncConfigurator implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties config) {
			return new LdioLdesClientUrlSync(
					config.getProperty(TARGET_BASE_URL),
					config.getProperty(TARGET_PIPELINE),
					Duration.parse(config.getOptionalProperty(REQUEST_TIMEOUT).orElse("PT30S")),
					config.getOptionalProperty(ADDED_TYPE).orElse(DEFAULT_ADDED_TYPE),
					config.getOptionalProperty(REMOVED_TYPE).orElse(DEFAULT_REMOVED_TYPE),
					config.getOptionalProperty(REFERENCE_PREDICATE).orElse(DEFAULT_REFERENCE_PREDICATE));
		}
	}
}
