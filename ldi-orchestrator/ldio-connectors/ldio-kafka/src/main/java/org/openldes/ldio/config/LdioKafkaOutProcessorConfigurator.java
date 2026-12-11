package org.openldes.ldio.config;

import org.openldes.ldi.extractor.PropertyPathExtractor;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.LdioKafkaOut;
import org.openldes.ldio.auth.KafkaSecurityConfigFactory;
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
import static org.openldes.ldio.config.KafkaOutConfigKeys.*;

public class LdioKafkaOutProcessorConfigurator implements LdioOutputConfigurator {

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
		final String bootstrapServers = config.getProperty(BOOTSTRAP_SERVERS);
		configProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
		configProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
		configProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
		configProps.putAll(KafkaSecurityConfigFactory.create(config, bootstrapServers));

		return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(configProps));
	}

}
