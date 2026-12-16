package org.openldes.ldio;

import org.apache.qpid.jms.JmsConnectionFactory;
import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.config.AmqpConnectionPropertyGroup;
import org.openldes.ldio.config.RemoteUrlExtractor;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.groups.RdfWriterPropertyGroup;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.jms.core.JmsTemplate;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties.RDF_WRITER;
import static org.openldes.ldio.config.AmqpConfig.*;

@LdioConnector(
		name = LdioAmqpOut.NAME,
		type = ConnectorType.OUTPUT,
		description = "Sends messages to an AMQP 1.0 queue, with the rdf-writer.content-type as \"contentType\" header.",
		propertyGroups = {AmqpConnectionPropertyGroup.class, RdfWriterPropertyGroup.class})
public class LdioAmqpOutConnector implements LdioOutputConfigurator {

	@Override
	public LdiComponent configure(ComponentProperties config) {
		final var pipelineName = config.getPipelineName();
		final var remoteUrl = new RemoteUrlExtractor(config).getRemoteUrl();
		final var connectionFactory =
				new JmsConnectionFactory(config.getProperty(USERNAME), config.getProperty(PASSWORD), remoteUrl);
		final var jmsTemplate = new JmsTemplate(connectionFactory);
		final var rdfWriter = LdiRdfWriter.getRdfWriter(
				new LdiRdfWriterProperties(config.extractNestedProperties(RDF_WRITER).getConfig())
		);
		return new LdioAmqpOut(config.getProperty(QUEUE), jmsTemplate, pipelineName, rdfWriter);
	}
}
