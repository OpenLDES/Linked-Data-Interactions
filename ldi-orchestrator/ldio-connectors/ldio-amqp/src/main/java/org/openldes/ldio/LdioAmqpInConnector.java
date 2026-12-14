package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFLanguages;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.config.AmqpConnectionPropertyGroup;
import org.openldes.ldio.config.JmsConfig;
import org.openldes.ldio.config.LdioAmqpInRegistrator;
import org.openldes.ldio.config.RemoteUrlExtractor;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.valueobjects.LdioAmpqInProperties;
import org.springframework.context.ApplicationEventPublisher;

import static org.openldes.ldio.config.AmqpConfig.*;

@LdioConnector(
		name = LdioAmqpIn.NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.REQUIRED,
		description = "Listens to messages from an AMQP 1.0 queue.",
		properties = @LdioProperty(name = CONTENT_TYPE,
				description = "Content-type suggestion for received messages of the queue. A \"contentType\" header on the message takes precedence",
				defaultValue = "application/n-quads",
				example = "application/n-quads",
				supportedValues = "Any content type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax)"),
		propertyGroups = AmqpConnectionPropertyGroup.class)
public class LdioAmqpInConnector implements LdioInputConfigurator {

	private final LdioAmqpInRegistrator ldioAmqpInRegistrator;
	private final ObservationRegistry observationRegistry;

	public LdioAmqpInConnector(LdioAmqpInRegistrator ldioAmqpInRegistrator, ObservationRegistry observationRegistry) {
		this.ldioAmqpInRegistrator = ldioAmqpInRegistrator;
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher applicationEventPublisher, ComponentProperties config) {
		final String pipelineName = config.getPipelineName();
		final String remoteUrl = new RemoteUrlExtractor(config).getRemoteUrl();
		final JmsConfig jmsConfig = new JmsConfig(config.getProperty(USERNAME), config.getProperty(PASSWORD),
				remoteUrl, config.getProperty(QUEUE));
		final LdioAmpqInProperties properties = new LdioAmpqInProperties(pipelineName, getContentType(config), jmsConfig);
		final LdioObserver ldioObserver = LdioObserver.register(LdioAmqpIn.NAME, pipelineName, observationRegistry);
		return new LdioAmqpIn(executor, adapter, ldioObserver, ldioAmqpInRegistrator, properties, applicationEventPublisher);
	}

	private String getContentType(ComponentProperties config) {
		return config
				.getOptionalProperty(CONTENT_TYPE)
				.map(RDFLanguages::contentTypeToLang)
				.map(Lang::getHeaderString)
				.orElse(Lang.NQUADS.getHeaderString());
	}
}
