package org.openldes.ldio;

import org.openldes.ldi.extractor.PropertyPathExtractor;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.auth.KafkaAuthStrategy;
import org.openldes.ldio.auth.SaslSslPlainConfigProvider;
import org.openldes.ldio.config.KafkaConnectionPropertyGroup;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.groups.RdfWriterPropertyGroup;
import org.openldes.ldio.exceptions.SecurityProtocolNotSupportedException;
import org.openldes.ldio.keyextractor.KafkaKeyExtractor;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.HashMap;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties.RDF_WRITER;
import static org.openldes.ldio.LdioKafkaOut.NAME;
import static org.openldes.ldio.auth.KafkaAuthStrategy.NO_AUTH;
import static org.openldes.ldio.auth.KafkaAuthStrategy.SASL_SSL_PLAIN;
import static org.openldes.ldio.config.KafkaOutConfigKeys.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Sends messages to a Kafka topic.",
		properties = {
				@LdioProperty(name = TOPIC, required = true,
						description = "Name of the topic",
						example = "quickstart-events"),
				@LdioProperty(name = KEY_PROPERTY_PATH,
						description = "Property path to extract the kafka key from the data model. Without it, messages have no key",
						example = "<http://purl.org/dc/terms/title>",
						supportedValues = "[ARQ property path](https://jena.apache.org/documentation/query/property_paths.html)")
		},
		propertyGroups = {KafkaConnectionPropertyGroup.class, RdfWriterPropertyGroup.class})
public class LdioKafkaOutConnector implements LdioOutputConfigurator {

	@Override
	public LdiComponent configure(ComponentProperties config) {
		final String topic = config.getProperty(TOPIC);
		final var kafkaTemplate = createKafkaTemplate(config);
		final var kafkaKeyExtractor = determineKafkaKeyExtractor(config);
		final LdiRdfWriterProperties writerProperties = new LdiRdfWriterProperties(
				config.extractNestedProperties(RDF_WRITER).getConfig());
		return new LdioKafkaOut(kafkaTemplate, topic, writerProperties, kafkaKeyExtractor);
	}

	private KafkaKeyExtractor determineKafkaKeyExtractor(ComponentProperties config) {
		final String propertyPath = config.getOptionalProperty(KEY_PROPERTY_PATH).orElse(null);
		if (propertyPath != null) {
			PropertyPathExtractor propertyPathExtractor = PropertyPathExtractor.from(propertyPath);

			return model -> propertyPathExtractor
					.getProperties(model)
					.stream()
					.findFirst()
					.map(RDFNode::toString)
					.orElse(null);
		} else {
			return model -> null;
		}
	}

	private KafkaTemplate<String, String> createKafkaTemplate(ComponentProperties config) {
		final var configProps = new HashMap<String, Object>();
		configProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, config.getProperty(BOOTSTRAP_SERVERS));
		configProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
		configProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

		var authStrategy = KafkaAuthStrategy.from(config.getOptionalProperty(SECURITY_PROTOCOL)
				.orElse(NO_AUTH.name()))
				.orElseThrow(() -> new SecurityProtocolNotSupportedException(SECURITY_PROTOCOL));

		if (SASL_SSL_PLAIN.equals(authStrategy)) {
			final String user = config.getProperty(SASL_JAAS_USER);
			final String password = config.getProperty(SASL_JAAS_PASSWORD);
			configProps.putAll(new SaslSslPlainConfigProvider().createSaslSslPlainConfig(user, password));
		}

		return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(configProps));
	}

}
