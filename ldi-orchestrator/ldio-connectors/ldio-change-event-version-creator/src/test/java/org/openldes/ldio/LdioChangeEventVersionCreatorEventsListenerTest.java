package org.openldes.ldio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openldes.ldi.changeevents.ChangeEventPredicates;
import org.openldes.ldi.changeevents.ChangeEventVersionCreator;
import org.openldes.ldi.changeevents.ObjectStateRepository;
import org.openldes.ldio.config.LdioChangeEventVersionCreatorEventsListenerConfig;
import org.openldes.ldio.pipeline.creation.events.PipelineDeletedEvent;
import org.openldes.ldio.pipeline.status.LdioPipelineEventsListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.ApplicationEventPublisher;

import java.util.regex.Pattern;

import static org.mockito.Mockito.verify;

@SpringBootTest(classes = LdioChangeEventVersionCreatorEventsListenerConfig.class)
@ExtendWith(MockitoExtension.class)
class LdioChangeEventVersionCreatorEventsListenerTest {
	private static final String PIPELINE = "pipeline-name";

	@SpyBean
	private LdioPipelineEventsListener<LdioChangeEventVersionCreator> listener;
	@Autowired
	private ApplicationEventPublisher eventPublisher;
	@Mock
	private ObjectStateRepository repository;

	@BeforeEach
	void setUp() {
		var creator = new ChangeEventVersionCreator(ChangeEventPredicates.defaults(),
				Pattern.compile("(x)"), Pattern.compile("y"), repository);
		listener.registerComponent(PIPELINE, new LdioChangeEventVersionCreator(creator, repository));
	}

	@Test
	void when_PipelineDeleted_then_RepositoryClosed() {
		eventPublisher.publishEvent(new PipelineDeletedEvent(PIPELINE));

		verify(repository).close();
	}
}
