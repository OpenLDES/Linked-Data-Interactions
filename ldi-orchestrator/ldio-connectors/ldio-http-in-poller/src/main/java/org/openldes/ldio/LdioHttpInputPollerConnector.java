package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.config.LdioHttpInputPollerProperties;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.HttpRequesterPropertyGroup;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;
import org.springframework.context.ApplicationEventPublisher;

import static org.openldes.ldio.LdioHttpInputPoller.NAME;
import static org.openldes.ldio.config.LdioHttpInputPollerProperties.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.REQUIRED,
		description = "Polls one or more target URLs on a schedule.",
		properties = {
				@LdioProperty(name = URL, type = PropertyType.LIST, required = true,
						description = "Target URL to poll from",
						example = "http://example.com/my-api",
						supportedValues = "HTTP and HTTPS urls (lists are supported)"),
				@LdioProperty(name = CRON,
						description = "Cron expression to declare when the polling should take place, in timezone UTC. Either cron or interval is required",
						example = "*/10 * * * * *",
						supportedValues = "[Spring Cron Expression](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/scheduling/support/CronExpression.html)"),
				@LdioProperty(name = INTERVAL, type = PropertyType.DURATION,
						description = "Deprecated, use cron. Polling interval. Either cron or interval is required; cron wins when both are set",
						example = "PT1S"),
				@LdioProperty(name = CONTINUE_ON_FAIL, type = PropertyType.BOOLEAN,
						description = "Indicates if polling continues when it results in a failure",
						defaultValue = "true",
						example = "true")
		},
		propertyGroups = HttpRequesterPropertyGroup.class)
public class LdioHttpInputPollerConnector implements LdioInputConfigurator {
	private static final LdioRequestExecutorSupplier ldioRequestExecutorSupplier = new LdioRequestExecutorSupplier();
	private final ObservationRegistry observationRegistry;

	public LdioHttpInputPollerConnector(ObservationRegistry observationRegistry) {
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioHttpInputPoller configure(LdiAdapter adapter, ComponentExecutor executor,
	                                     ApplicationEventPublisher applicationEventPublisher, ComponentProperties properties) {
		final var ldioObserver = LdioObserver.register(NAME, properties.getPipelineName(), observationRegistry);
		final var requestExecutor = ldioRequestExecutorSupplier.getRequestExecutor(properties);
		final var ldioHttpInPollerProperties = LdioHttpInputPollerProperties.fromComponentProperties(properties);
		final var httpInputPoller = new LdioHttpInputPoller(executor, adapter, ldioObserver, requestExecutor, ldioHttpInPollerProperties, applicationEventPublisher);
		httpInputPoller.start();
		return httpInputPoller;
	}
}
