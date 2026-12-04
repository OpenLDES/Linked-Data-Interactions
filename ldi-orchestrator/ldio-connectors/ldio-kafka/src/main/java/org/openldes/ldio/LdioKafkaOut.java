package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.openldes.ldio.keyextractor.KafkaKeyExtractor;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.kafka.core.KafkaTemplate;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriter.getRdfWriter;
import static org.openldes.ldio.config.KafkaOutConfigKeys.CONTENT_TYPE;

public class LdioKafkaOut implements LdiDatasetOutput {
	public static final String NAME = "Ldio:KafkaOut";
	private final KafkaTemplate<String, String> kafkaTemplate;
	private final Lang lang;
	private final String topic;
	private final KafkaKeyExtractor keyExtractor;
	private final LdiRdfWriter ldiRdfWriter;

	public LdioKafkaOut(KafkaTemplate<String, String> kafkaTemplate, String topic,
			LdiRdfWriterProperties writerProperties, KafkaKeyExtractor keyExtractor) {
		this.kafkaTemplate = kafkaTemplate;
		this.topic = topic;
		this.lang = writerProperties.getLang();
		this.keyExtractor = keyExtractor;
		this.ldiRdfWriter = getRdfWriter(writerProperties);
	}

	@Override
	public void accept(Model model) {
		kafkaTemplate.send(createProducerRecord(lang, topic, ldiRdfWriter.write(model), keyExtractor.getKey(model)));
	}

	/**
	 * Sends a member with named graphs; its key can be stated in any of its graphs.
	 */
	@Override
	public void acceptDataset(Dataset dataset) {
		final String key = keyExtractor.getKey(DatasetBridge.readOnlyUnion(dataset));
		kafkaTemplate.send(createProducerRecord(lang, topic, ldiRdfWriter.writeDataset(dataset), key));
	}

	private ProducerRecord<String, String> createProducerRecord(Lang lang, String topic, String value, String key) {
		final var headers = new RecordHeaders().add(CONTENT_TYPE, lang.getHeaderString().getBytes());
		return new ProducerRecord<>(topic, null, key, value, headers);
	}

}
