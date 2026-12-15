package org.openldes.ldio.config;

import org.openldes.ldi.requestexecutor.services.RequestExecutorFactory;
import org.openldes.ldi.requestexecutor.valueobjects.HttpTimeouts;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.LdioLdesClient;
import org.openldes.ldio.LdioLdesClientProperties;
import org.openldes.ldio.management.status.ClientStatusConsumer;
import org.openldes.ldio.management.status.ClientStatusService;
import org.openldes.ldio.management.urls.LdesClientUrlRegistry;
import org.openldes.ldio.management.urls.LdesClientUrls;
import org.openldes.ldio.management.urls.StartingUrlResolver;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;
import io.micrometer.observation.ObservationRegistry;
import ldes.client.eventstreamproperties.EventStreamPropertiesFetcher;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;

public class LdioLdesClientConfigurator implements LdioInputConfigurator {
	private final ClientStatusService clientStatusService;
	private final ObservationRegistry observationRegistry;
	private final LdesClientUrlRegistry ldesClientUrlRegistry;
	private final LdioRequestExecutorSupplier requestExecutorSupplier;

	public LdioLdesClientConfigurator(ClientStatusService clientStatusService, ObservationRegistry observationRegistry) {
		this(clientStatusService, observationRegistry, new LdesClientUrlRegistry());
	}

	public LdioLdesClientConfigurator(ClientStatusService clientStatusService, ObservationRegistry observationRegistry,
	                                  LdesClientUrlRegistry ldesClientUrlRegistry) {
		this.clientStatusService = clientStatusService;
		this.observationRegistry = observationRegistry;
		this.ldesClientUrlRegistry = ldesClientUrlRegistry;
		requestExecutorSupplier = new LdioRequestExecutorSupplier(new RequestExecutorFactory(false));
	}

	@Override
	public LdioInput configure(LdiAdapter adapter, ComponentExecutor componentExecutor,
	                           ApplicationEventPublisher applicationEventPublisher,
	                           ComponentProperties properties) {
		final String pipelineName = properties.getPipelineName();
		final LdioLdesClientProperties ldioLdesClientProperties = LdioLdesClientProperties.fromComponentProperties(properties);
		final var requestExecutor = requestExecutorSupplier.getRequestExecutor(properties);
		final EventStreamPropertiesFetcher eventStreamPropertiesFetcher = new EventStreamPropertiesFetcher(requestExecutor);
		final var clientStatusConsumer = new ClientStatusConsumer(pipelineName, clientStatusService);
		final var ldesClientMemberSupplier = new MemberSupplierFactory(ldioLdesClientProperties, eventStreamPropertiesFetcher, requestExecutor, clientStatusConsumer).createMemberSupplier();
		final boolean keepState = ldioLdesClientProperties.isKeepStateEnabled();
		final LdioObserver ldioObserver = LdioObserver.register(LdioLdesClient.NAME, pipelineName, observationRegistry);
		final var ldesClient = new LdioLdesClient(componentExecutor, ldioObserver, ldesClientMemberSupplier.memberSupplier(),
				applicationEventPublisher, keepState, clientStatusConsumer, ldioLdesClientProperties.isAwaitNewUrlsEnabled());
		if (ldioLdesClientProperties.isDynamicUrlsEnabled()) {
			ldesClientUrlRegistry.register(pipelineName, new LdesClientUrls(pipelineName,
					ldesClientMemberSupplier.treeNodeProcessor(), createStartingUrlResolver(properties, ldioLdesClientProperties)));
		}
		ldesClient.start();
		return ldesClient;
	}

	/**
	 * The liveness check gets its own RequestExecutor: no retries and no rate limiter, so a caller gets an answer
	 * quickly, and the url-check-timeout as timeouts, instead of the long timeouts of the crawl
	 */
	private StartingUrlResolver createStartingUrlResolver(ComponentProperties properties, LdioLdesClientProperties clientProperties) {
		final Duration timeout = clientProperties.getUrlCheckTimeout();
		final var checkRequestExecutor = requestExecutorSupplier
				.getRequestExecutorWithoutRetriesAndRateLimit(properties, new HttpTimeouts(timeout, timeout, timeout));
		return new StartingUrlResolver(checkRequestExecutor, clientProperties.getSourceFormat(), timeout);
	}

	@Override
	public boolean isAdapterRequired() {
		return false;
	}
}
