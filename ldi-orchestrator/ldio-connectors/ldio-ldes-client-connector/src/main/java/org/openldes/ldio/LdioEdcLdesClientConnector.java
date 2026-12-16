package org.openldes.ldio;

import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.requestexecutor.executor.edc.services.MemoryTokenService;
import org.openldes.ldi.requestexecutor.executor.edc.services.MemoryTokenServiceLifecycle;
import org.openldes.ldi.requestexecutor.executor.edc.services.MemoryTransferService;
import org.openldes.ldi.requestexecutor.executor.edc.valueobjects.EdcUrlProxy;
import org.openldes.ldi.requestexecutor.services.RequestExecutorFactory;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.config.MemberSupplierFactory;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.groups.StatePersistencePropertyGroup;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.event.LdesClientConnectorApiCreatedEvent;
import org.openldes.ldio.management.status.ClientStatusConsumer;
import org.openldes.ldio.management.status.ClientStatusService;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import io.micrometer.observation.ObservationRegistry;
import ldes.client.eventstreamproperties.EventStreamPropertiesFetcher;
import ldes.client.treenodesupplier.membersuppliers.MemberSupplier;
import org.springframework.context.ApplicationEventPublisher;

import static org.openldes.ldio.LdioEdcLdesClientConnector.*;

/**
 * {@code Ldio:LdesClientConnector}: the LDES client, consuming an LDES through an EDC (Eclipse Dataspace Connector).
 */
@LdioConnector(
		name = NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.NONE,
		description = "LDES client that consumes an LDES through an EDC (Eclipse Dataspace Connector).",
		properties = {
				@LdioProperty(name = CONNECTOR_TRANSFER_URL, required = true,
						description = "The transfer url of the EDC connector which has to be called to start a transfer",
						example = "http://consumer-connector:29193/management/v2/transferprocesses",
						supportedValues = "HTTP and HTTPS urls"),
				@LdioProperty(name = PROXY_URL_TO_REPLACE,
						description = "Makes it possible to proxy a part of the url of the LDES. Indicates which part of the url should be replaced",
						example = "http://ldes-behind-connectors.dev"),
				@LdioProperty(name = PROXY_URL_REPLACEMENT,
						description = "Makes it possible to proxy a part of the url of the LDES. Indicates the replacement url part",
						example = "http://consumer-connector:29193")
		},
		propertyGroups = {LdesClientPropertyGroup.class, StatePersistencePropertyGroup.class})
public class LdioEdcLdesClientConnector implements LdioInputConfigurator {

	public static final String NAME = "Ldio:LdesClientConnector";
	public static final String CONNECTOR_TRANSFER_URL = "connector-transfer-url";
	public static final String PROXY_URL_TO_REPLACE = "proxy-url-to-replace";
	public static final String PROXY_URL_REPLACEMENT = "proxy-url-replacement";
	private final ApplicationEventPublisher eventPublisher;
	private final ClientStatusService clientStatusService;
	private final ObservationRegistry observationRegistry;
	private final RequestExecutorFactory requestExecutorFactory = new RequestExecutorFactory(false);
	private final RequestExecutor baseRequestExecutor = requestExecutorFactory.createNoAuthExecutor();

	public LdioEdcLdesClientConnector(ApplicationEventPublisher eventPublisher, ClientStatusService clientStatusService,
	                                  ObservationRegistry observationRegistry) {
		this.eventPublisher = eventPublisher;
		this.clientStatusService = clientStatusService;
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher applicationEventPublisher, ComponentProperties properties) {
		final String pipelineName = properties.getPipelineName();
		final LdioLdesClientProperties ldioLdesClientProperties = LdioLdesClientProperties.fromComponentProperties(properties);
		final var connectorTransferUrl = properties.getProperty(CONNECTOR_TRANSFER_URL);
		final var transferService = new MemoryTransferService(baseRequestExecutor, connectorTransferUrl);
		final var memoryTokenServiceLifecycle = new MemoryTokenServiceLifecycle();
		final var tokenService = new MemoryTokenService(transferService, memoryTokenServiceLifecycle);

		final var urlProxy = getEdcUrlProxy(properties);
		final var edcRequestExecutor = requestExecutorFactory.createEdcExecutor(baseRequestExecutor, tokenService,
				urlProxy);
		final var eventStreamPropertiesFetcher = new EventStreamPropertiesFetcher(edcRequestExecutor);
		final var clientStatusConsumer = new ClientStatusConsumer(pipelineName, clientStatusService);
		eventPublisher.publishEvent(new LdesClientConnectorApiCreatedEvent(pipelineName, new LdioLdesClientConnectorApi(transferService, tokenService)));
		final MemberSupplier memberSupplier = new MemberSupplierFactory(
				ldioLdesClientProperties,
				eventStreamPropertiesFetcher,
				edcRequestExecutor,
				clientStatusConsumer
		).getMemberSupplier();

		final boolean keepState = ldioLdesClientProperties.isKeepStateEnabled();
		final LdioObserver ldioObserver = LdioObserver.register(NAME, pipelineName, observationRegistry);
		final var ldesClient = new LdioLdesClient(executor, ldioObserver, memberSupplier,
				applicationEventPublisher, keepState, clientStatusConsumer);
		ldesClient.start();
		return ldesClient;
	}

	private static EdcUrlProxy getEdcUrlProxy(ComponentProperties properties) {
		final var proxyUrlToReplace = properties.getOptionalProperty(PROXY_URL_TO_REPLACE).orElse("");
		final var proxyUrlReplacement = properties.getOptionalProperty(PROXY_URL_REPLACEMENT).orElse("");
		return new EdcUrlProxy(proxyUrlToReplace, proxyUrlReplacement);
	}
}
