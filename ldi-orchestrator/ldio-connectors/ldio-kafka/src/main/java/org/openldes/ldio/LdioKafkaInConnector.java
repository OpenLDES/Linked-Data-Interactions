package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.config.KafkaConnectionPropertyGroup;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;

import static org.openldes.ldio.LdioKafkaIn.NAME;
import static org.openldes.ldio.config.KafkaInConfigKeys.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.REQUIRED,
		description = "Listens to messages from a Kafka topic.",
		properties = {
				@LdioProperty(name = TOPICS, required = true,
						description = "Names of the topics (comma separated)",
						example = "quickstart-events"),
				@LdioProperty(name = CONTENT_TYPE,
						description = "Content type of the messages, passed to the adapter",
						defaultValue = "application/n-quads",
						example = "application/n-quads",
						supportedValues = "Any type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax)"),
				@LdioProperty(name = GROUP_ID,
						description = "Group identifier the consumer belongs to. Defaults to ldio-{orchestrator name}-{pipeline name}",
						example = "group-1"),
				@LdioProperty(name = AUTO_OFFSET_RESET,
						description = "Where to start reading when the consumer group has no committed offset",
						defaultValue = "earliest",
						example = "latest",
						supportedValues = "earliest, latest, none or by_duration:{ISO 8601 duration}, see [auto.offset.reset](https://kafka.apache.org/documentation/#consumerconfigs_auto.offset.reset)")
		},
		propertyGroups = KafkaConnectionPropertyGroup.class)
public class LdioKafkaInConnector implements LdioInputConfigurator {
	private final ObservationRegistry observationRegistry;

	public LdioKafkaInConnector(ObservationRegistry observationRegistry) {
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor,
	                           ApplicationEventPublisher applicationEventPublisher, ComponentProperties config) {
		final LdioObserver ldioObserver = LdioObserver.register(NAME, config.getPipelineName(), observationRegistry);
		return new LdioKafkaIn(executor, adapter, ldioObserver, applicationEventPublisher, config);
	}
}
