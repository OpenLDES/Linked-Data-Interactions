package org.openldes.ldio.config;

import io.micrometer.observation.ObservationRegistry;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.CloudEventsCursorRepository;
import org.openldes.ldio.LdioCloudEventsHttpIn;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.openldes.ldio.LdioCloudEventsHttpIn.NAME;

@Configuration
public class LdioCloudEventsHttpInAutoConfig {
	private static final LdioRequestExecutorSupplier ldioRequestExecutorSupplier = new LdioRequestExecutorSupplier();

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioInputConfigurator cloudEventsHttpInConfigurator(ObservationRegistry observationRegistry) {
		return new CloudEventsHttpInConfigurator(observationRegistry);
	}

	public static class CloudEventsHttpInConfigurator implements LdioInputConfigurator {
		private final ObservationRegistry observationRegistry;

		public CloudEventsHttpInConfigurator(ObservationRegistry observationRegistry) {
			this.observationRegistry = observationRegistry;
		}

		@Override
		public LdioCloudEventsHttpIn configure(LdiAdapter adapter, ComponentExecutor executor,
											  ApplicationEventPublisher applicationEventPublisher, ComponentProperties properties) {
			final var inputProperties = LdioCloudEventsHttpInProperties.fromComponentProperties(properties);
			final var requestExecutor = ldioRequestExecutorSupplier.getRequestExecutor(properties);
			final var ldioObserver = LdioObserver.register(NAME, properties.getPipelineName(), observationRegistry);
			final CloudEventsCursorRepository repository = CloudEventsCursorRepositoryFactory.getRepository(properties);
			final LdioCloudEventsHttpIn input;
			try {
				input = new LdioCloudEventsHttpIn(executor, ldioObserver, requestExecutor, inputProperties, repository,
						applicationEventPublisher);
			} catch (RuntimeException e) {
				repository.close();
				throw e;
			}
			input.start();
			return input;
		}

		@Override
		public boolean isAdapterRequired() {
			return false;
		}
	}
}
