package org.openldes.ldio.config;

import jakarta.json.Json;
import org.openldes.ldi.cloudevents.CloudEventsPayloadParser;
import org.openldes.ldi.rdf.parser.JenaContextProvider;
import org.openldes.ldio.LdioCloudEventsPayloadParser;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.StringReader;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.openldes.ldio.LdioCloudEventsPayloadParser.NAME;

@Configuration
public class LdioCloudEventsPayloadParserAutoConfig {

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioTransformerConfigurator ldioCloudEventsPayloadParserConfigurator() {
		return new LdioCloudEventsPayloadParserConfigurator();
	}

	public static class LdioCloudEventsPayloadParserConfigurator implements LdioTransformerConfigurator {
		private static final String PREFIX = "payload-contexts.";

		@Override
		public LdioTransformer configure(ComponentProperties properties) {
			final Map<String, Object> contexts = new LinkedHashMap<>();
			int i = 0;
			// the first entry is mandatory: a missing one raises ConfigPropertyMissingException
			do {
				final String dataschema = properties.getProperty(PREFIX + i + ".dataschema");
				contexts.put(dataschema, toContext(properties.getProperty(PREFIX + i + ".context")));
				i++;
			} while (properties.getOptionalProperty(PREFIX + i + ".dataschema").isPresent());

			final int maxCacheCapacity = properties.getOptionalInteger("max-jsonld-cache-capacity").orElse(100);
			final var jenaContext = JenaContextProvider.create().withMaxJsonLdCacheCapacity(maxCacheCapacity).getContext();
			return new LdioCloudEventsPayloadParser(new CloudEventsPayloadParser(contexts, jenaContext));
		}

		private static Object toContext(String value) {
			final String trimmed = value.trim();
			if (trimmed.startsWith("{")) {
				try (var reader = Json.createReader(new StringReader(trimmed))) {
					return reader.readObject();
				}
			}
			if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("file:")) {
				return trimmed;
			}
			return Path.of(trimmed).toAbsolutePath().toUri().toString();
		}
	}
}
