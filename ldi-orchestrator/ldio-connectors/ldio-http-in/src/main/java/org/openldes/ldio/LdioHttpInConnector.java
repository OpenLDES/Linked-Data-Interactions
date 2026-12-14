package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.event.HttpInPipelineCreatedEvent;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;

import static org.openldes.ldio.LdioHttpInProcess.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.REQUIRED,
		description = "HTTP listener: data POSTed to http://{hostname}:{port}/{pipeline name} enters the pipeline.")
public class LdioHttpInConnector implements LdioInputConfigurator {
	private final ApplicationEventPublisher eventPublisher;
	private final ObservationRegistry observationRegistry;

	public LdioHttpInConnector(ApplicationEventPublisher eventPublisher, ObservationRegistry observationRegistry) {
		this.eventPublisher = eventPublisher;
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioInput configure(LdiAdapter adapter,
	                           ComponentExecutor executor,
	                           ApplicationEventPublisher applicationEventPublisher,
	                           ComponentProperties config) {
		String pipelineName = config.getPipelineName();

		LdioObserver ldioObserver = LdioObserver.register(NAME, pipelineName, observationRegistry);
		LdioHttpInProcess ldioHttpIn = new LdioHttpInProcess(executor, adapter, ldioObserver, applicationEventPublisher);

		eventPublisher.publishEvent(new HttpInPipelineCreatedEvent(pipelineName, ldioHttpIn));
		ldioHttpIn.start();
		return ldioHttpIn;
	}
}
