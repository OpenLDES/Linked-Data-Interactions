package org.openldes.ldio.listener;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;

/**
 * Halts the pipeline when a record fails and leaves its offset uncommitted, so the record is
 * processed again after the pipeline is resumed.
 */
public class HaltOnFailureErrorHandler implements CommonErrorHandler {

	private final Runnable haltPipeline;

	public HaltOnFailureErrorHandler(Runnable haltPipeline) {
		this.haltPipeline = haltPipeline;
	}

	@Override
	public boolean handleOne(Exception thrownException, ConsumerRecord<?, ?> record,
							 Consumer<?, ?> consumer, MessageListenerContainer container) {
		haltPipeline.run();
		consumer.seek(new TopicPartition(record.topic(), record.partition()), record.offset());
		return true;
	}

	@Override
	public boolean isAckAfterHandle() {
		return false;
	}
}
