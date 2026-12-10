package org.openldes.ldio;

import com.apicatalog.jsonld.JsonLdOptions;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.lang.LangJSONLD11;
import org.apache.jena.sparql.util.Context;
import org.openldes.ldi.cloudevents.CloudEventsEnvelopeParser;
import org.openldes.ldi.cloudevents.LinkHeaderContext;
import org.openldes.ldi.rdf.parser.JenaContextProvider;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.requestexecutor.valueobjects.GetRequest;
import org.openldes.ldi.requestexecutor.valueobjects.RequestHeader;
import org.openldes.ldi.requestexecutor.valueobjects.RequestHeaders;
import org.openldes.ldi.requestexecutor.valueobjects.Response;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.config.LdioCloudEventsHttpInProperties;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reads a feed of numbered pages of CloudEvents and emits one RDF model per event. Remembers per pipeline which page
 * it is on and how many events of that page it already emitted, so a growing last page only yields its new events.
 * Delivery is at-least-once: the cursor is saved after the events are handed to the pipeline.
 */
public class LdioCloudEventsHttpIn extends LdioInput implements Runnable {
	public static final String NAME = "Ldio:CloudEventsHttpIn";
	static final String PROBE_EVENT = "{\"specversion\":\"1.0\",\"id\":\"probe\",\"data\":{\"x\":1}}";
	private static final Logger log = LoggerFactory.getLogger(LdioCloudEventsHttpIn.class);
	private static final String LINK = "Link";
	private static final String ETAG = "ETag";
	private static final String IF_NONE_MATCH = "If-None-Match";

	private final RequestExecutor requestExecutor;
	private final LdioCloudEventsHttpInProperties properties;
	private final CloudEventsCursorRepository repository;
	private final Context jenaContext;
	private final CloudEventsEnvelopeParser overrideParser;
	private final ThreadPoolTaskScheduler scheduler;
	private final Object runLock = new Object();
	private final AtomicBoolean shutDown = new AtomicBoolean();
	private ScheduledFuture<?> scheduledPoll;

	/**
	 * @throws org.openldes.ldi.cloudevents.DataNotJsonLiteralException when the configured envelope context does not
	 *                                                                  map <code>data</code> as <code>@json</code>
	 */
	public LdioCloudEventsHttpIn(ComponentExecutor executor, LdioObserver ldioObserver, RequestExecutor requestExecutor,
								 LdioCloudEventsHttpInProperties properties, CloudEventsCursorRepository repository,
								 ApplicationEventPublisher applicationEventPublisher) {
		super(executor, null, ldioObserver, applicationEventPublisher);
		this.requestExecutor = requestExecutor;
		this.properties = properties;
		this.repository = repository;
		this.jenaContext = JenaContextProvider.create()
				.withMaxJsonLdCacheCapacity(properties.getMaxJsonLdCacheCapacity())
				.getContext();
		// keeps the LRU document cache of the provider, but refuses any context that is not http(s)
		final JsonLdOptions jsonLdOptions = (JsonLdOptions) jenaContext.get(LangJSONLD11.JSONLD_OPTIONS);
		jsonLdOptions.setDocumentLoader(new HttpOnlyDocumentLoader(jsonLdOptions.getDocumentLoader()));
		this.overrideParser = properties.getEnvelopeContext().map(this::parserWith).orElse(null);
		if (overrideParser != null) {
			// fail at start-up, not at the first page, when the configured context turns data into nested RDF
			overrideParser.parse(PROBE_EVENT);
		}
		this.scheduler = new ThreadPoolTaskScheduler();
		this.scheduler.setWaitForTasksToCompleteOnShutdown(false);
		this.scheduler.setErrorHandler(t -> log.error(t.getMessage(), t));
	}

	@Override
	public void start() {
		super.start();
		startScheduler();
	}

	private void startScheduler() {
		scheduler.initialize();
		scheduledPoll = scheduler.scheduleAtFixedRate(this, Instant.now(), properties.getInterval());
	}

	@Override
	public void run() {
		synchronized (runLock) {
			if (shutDown.get()) {
				return;
			}
			try {
				readPages();
			} catch (RuntimeException e) {
				log.error("Pipeline \"{}\": reading the CloudEvents feed failed: {}", properties.getPipelineName(), e.getMessage(), e);
			}
		}
	}

	private void readPages() {
		final String pipeline = properties.getPipelineName();
		Optional<CloudEventsCursor> cursor = Optional.of(repository.get(pipeline)
				.orElse(new CloudEventsCursor(properties.getStartPage(), 0, null)));
		while (cursor.isPresent()) {
			cursor = readPage(pipeline, cursor.get());
		}
	}

	/**
	 * Reads the page of the cursor and emits its new events.
	 *
	 * @return the cursor of the next page when this page is complete and the next one is read now, empty to stop
	 */
	private Optional<CloudEventsCursor> readPage(String pipeline, CloudEventsCursor cursor) {
		final String pageUrl = properties.pageUrl(cursor.page());
		final RequestHeaders headers = cursor.etag() == null
				? RequestHeaders.empty()
				: RequestHeaders.of(new RequestHeader(IF_NONE_MATCH, cursor.etag()));
		log.atDebug().log("Fetching {}", pageUrl);
		final Response response = requestExecutor.execute(new GetRequest(pageUrl, headers));

		if (response.isNotModified()) {
			return readNotModifiedPage(pipeline, cursor, pageUrl, response);
		}
		if (!response.isSuccess()) {
			log.error("Pipeline \"{}\": GET {} returned {}", pipeline, pageUrl, response.getHttpStatus());
			return Optional.empty();
		}
		final Optional<List<Model>> models = parse(response, pageUrl);
		if (models.isEmpty()) {
			return Optional.empty();
		}

		final List<Model> events = models.get();
		if (events.isEmpty() && isComplete(response)) {
			logEmptyCompletePage(pipeline, pageUrl);
			return Optional.empty();
		}
		for (int i = cursor.eventsDone(); i < events.size(); i++) {
			processModel(events.get(i));
		}
		if (isComplete(response)) {
			// one save: the cursor never rests on a closed page with its ETag
			return Optional.of(nextPage(pipeline, cursor));
		}
		final int eventsDone = Math.max(cursor.eventsDone(), events.size());
		repository.save(pipeline,
				new CloudEventsCursor(cursor.page(), eventsDone, response.getFirstHeaderValue(ETAG).orElse(null)));
		return Optional.empty();
	}

	/**
	 * A page can be closed without its body changing: the 304 still says whether it is complete.
	 *
	 * @return the cursor of the next page when this page is now complete, empty to stop
	 */
	private Optional<CloudEventsCursor> readNotModifiedPage(String pipeline, CloudEventsCursor cursor, String pageUrl,
	                                                        Response response) {
		if (!isComplete(response)) {
			log.atDebug().log("{} not modified", pageUrl);
			return Optional.empty();
		}
		if (cursor.eventsDone() == 0) {
			// the page we saw empty is now complete without new events
			logEmptyCompletePage(pipeline, pageUrl);
			return Optional.empty();
		}
		return Optional.of(nextPage(pipeline, cursor));
	}

	/**
	 * A complete page without events is taken as the end of the feed for this run: the cursor does not move past it,
	 * so a feed that marks every page beyond its end as complete cannot run the cursor away.
	 */
	private static void logEmptyCompletePage(String pipeline, String pageUrl) {
		log.warn("Pipeline \"{}\": {} is complete but has no events; treated as the end of the feed, the page is read again at the next poll",
				pipeline, pageUrl);
	}

	private boolean isComplete(Response response) {
		return response.getFirstHeaderValue(properties.getPageCompleteHeader())
				.map(value -> value.trim().equalsIgnoreCase("true"))
				.orElse(false);
	}

	private CloudEventsCursor nextPage(String pipeline, CloudEventsCursor cursor) {
		final CloudEventsCursor next = new CloudEventsCursor(cursor.page() + 1, 0, null);
		repository.save(pipeline, next);
		return next;
	}

	/**
	 * @return the events of the page, or empty when the page cannot be converted (logged): nothing of it is emitted
	 */
	private Optional<List<Model>> parse(Response response, String pageUrl) {
		final String pipeline = properties.getPipelineName();
		final CloudEventsEnvelopeParser parser;
		if (overrideParser != null) {
			parser = overrideParser;
		} else {
			final List<String> linkHeaders = response.getFirstHeaderValue(LINK).map(List::of).orElse(List.of());
			final Optional<String> contextIri = LinkHeaderContext.contextIri(linkHeaders, pageUrl);
			if (contextIri.isEmpty()) {
				log.error("Pipeline \"{}\": {} has no Link header with rel=\"http://www.w3.org/ns/json-ld#context\" " +
						"and no envelope-context is configured: its events cannot be converted", pipeline, pageUrl);
				return Optional.empty();
			}
			parser = parserWith(contextIri.get());
		}
		try {
			return Optional.of(parser.parse(response.getBodyAsString().orElse("[]")));
		} catch (RuntimeException e) {
			log.error("Pipeline \"{}\": the events of {} cannot be converted: {}", pipeline, pageUrl, e.getMessage());
			return Optional.empty();
		}
	}

	private CloudEventsEnvelopeParser parserWith(Object envelopeContext) {
		final List<Object> contexts = new ArrayList<>();
		contexts.add(envelopeContext);
		contexts.addAll(properties.getExtraContexts());
		return new CloudEventsEnvelopeParser(contexts, jenaContext);
	}

	@Override
	public void shutdown() {
		if (shutDown.getAndSet(true)) {
			return;
		}
		scheduler.destroy();
		// waits for a run in progress, so the repository is not closed under it
		synchronized (runLock) {
			repository.close();
		}
	}

	@Override
	protected synchronized void resume() {
		startScheduler();
	}

	@Override
	protected synchronized void pause() {
		if (scheduledPoll != null) {
			scheduledPoll.cancel(false);
		}
	}
}
