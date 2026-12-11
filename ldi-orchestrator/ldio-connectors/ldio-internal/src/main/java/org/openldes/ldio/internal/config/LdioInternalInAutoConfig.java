package org.openldes.ldio.internal.config;

import io.micrometer.observation.ObservationRegistry;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.internal.InternalPipelineRegistry;
import org.openldes.ldio.internal.LdioInternalIn;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.openldes.ldio.internal.LdioInternalIn.NAME;

@Configuration
public class LdioInternalInAutoConfig {

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioInputConfigurator ldioInternalInConfigurator(InternalPipelineRegistry registry,
	                                                        ObservationRegistry observationRegistry) {
		return new LdioInternalInConfigurator(registry, observationRegistry);
	}

	public static class LdioInternalInConfigurator implements LdioInputConfigurator {
		private final InternalPipelineRegistry registry;
		private final ObservationRegistry observationRegistry;

		public LdioInternalInConfigurator(InternalPipelineRegistry registry, ObservationRegistry observationRegistry) {
			this.registry = registry;
			this.observationRegistry = observationRegistry;
		}

		@Override
		public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor,
		                           ApplicationEventPublisher applicationEventPublisher, ComponentProperties config) {
			final String pipelineName = config.getPipelineName();
			final LdioObserver observer = LdioObserver.register(NAME, pipelineName, observationRegistry);
			final LdioInternalIn internalIn = new LdioInternalIn(pipelineName, executor, observer, applicationEventPublisher, registry);
			registry.register(pipelineName, internalIn);
			internalIn.start();
			return internalIn;
		}

		@Override
		public boolean isAdapterRequired() {
			return false;
		}
	}
}
