package org.openldes.ldio.config;

import org.openldes.ldio.LdioChangeEventVersionCreator;
import org.openldes.ldio.pipeline.status.LdioPipelineEventsListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LdioChangeEventVersionCreatorEventsListenerConfig {
	// a name of its own: another connector's listener bean must not be replaced by this one
	@Bean
	public LdioPipelineEventsListener<LdioChangeEventVersionCreator> ldioChangeEventVersionCreatorEventsListener() {
		return new LdioPipelineEventsListener.Builder<LdioChangeEventVersionCreator>()
				.withStopBehavior(LdioChangeEventVersionCreator::shutdown)
				.build();
	}
}
