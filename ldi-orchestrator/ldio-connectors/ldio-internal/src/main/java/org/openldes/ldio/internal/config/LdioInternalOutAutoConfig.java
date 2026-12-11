package org.openldes.ldio.internal.config;

import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.internal.InternalPipelineRegistry;
import org.openldes.ldio.internal.LdioInternalOut;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidConfigException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.openldes.ldio.internal.LdioInternalOut.NAME;
import static org.openldes.ldio.pipeline.PipelineConfig.NAME_PATTERN;

@Configuration
public class LdioInternalOutAutoConfig {
	static final String PIPELINE = "pipeline";
	static final String FALLBACK_PIPELINE = "fallback-pipeline";

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioOutputConfigurator ldioInternalOutConfigurator(InternalPipelineRegistry registry) {
		return new LdioInternalOutConfigurator(registry);
	}

	public static class LdioInternalOutConfigurator implements LdioOutputConfigurator {
		private final InternalPipelineRegistry registry;

		public LdioInternalOutConfigurator(InternalPipelineRegistry registry) {
			this.registry = registry;
		}

		@Override
		public LdiComponent configure(ComponentProperties config) {
			final String pipeline = config.getOptionalProperty(PIPELINE)
					.orElseThrow(() -> invalid(config, "'%s' is required".formatted(PIPELINE)));
			validatePipelineName(config, PIPELINE, pipeline);

			final String fallbackPipeline = config.getOptionalProperty(FALLBACK_PIPELINE).orElse(null);
			if (fallbackPipeline != null) {
				validatePipelineName(config, FALLBACK_PIPELINE, fallbackPipeline);
			}

			return new LdioInternalOut(config.getPipelineName(), pipeline, fallbackPipeline, registry);
		}

		private static void validatePipelineName(ComponentProperties config, String key, String name) {
			if (!name.matches(NAME_PATTERN)) {
				throw invalid(config, "'%s' is not a valid pipeline name in '%s'".formatted(name, key));
			}
			if (name.equals(config.getPipelineName())) {
				throw invalid(config, "pipeline '%s' can't deliver to itself".formatted(name));
			}
		}

		private static InvalidConfigException invalid(ComponentProperties config, String message) {
			return new InvalidConfigException("pipeline '%s', %s: %s".formatted(config.getPipelineName(), NAME, message));
		}
	}
}
