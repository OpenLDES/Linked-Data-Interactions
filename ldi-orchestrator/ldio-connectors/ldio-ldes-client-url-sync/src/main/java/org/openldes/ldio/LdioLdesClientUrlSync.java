package org.openldes.ldio;

import org.apache.jena.rdf.model.*;
import org.apache.jena.vocabulary.RDF;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.exceptions.LdesClientUrlSyncException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Applies access events to the urls of a running <code>Ldio:LdesClient</code> pipeline with <code>dynamic-urls</code>
 * enabled, through its admin API: an added event posts its reference, a removed event deletes it. The event types
 * and the reference predicate are configurable.
 * Anything else, or a non-2xx answer, makes the output fail.
 */
public class LdioLdesClientUrlSync implements LdiOutput {
	public static final String NAME = "Ldio:LdesClientUrlSync";
	public static final String DEFAULT_ADDED_TYPE = "https://w3id.org/ldes#EventStreamAdded";
	public static final String DEFAULT_REMOVED_TYPE = "https://w3id.org/ldes#EventStreamRemoved";
	public static final String DEFAULT_REFERENCE_PREDICATE = "https://w3id.org/ldes#reference";
	private static final Logger log = LoggerFactory.getLogger(LdioLdesClientUrlSync.class);

	private final HttpClient httpClient = HttpClient.newHttpClient();
	private final String urlsEndpoint;
	private final Duration requestTimeout;
	private final Resource addedType;
	private final Resource removedType;
	private final Property referencePredicate;

	public LdioLdesClientUrlSync(String targetBaseUrl, String targetPipeline, Duration requestTimeout) {
		this(targetBaseUrl, targetPipeline, requestTimeout, DEFAULT_ADDED_TYPE, DEFAULT_REMOVED_TYPE, DEFAULT_REFERENCE_PREDICATE);
	}

	public LdioLdesClientUrlSync(String targetBaseUrl, String targetPipeline, Duration requestTimeout,
	                             String addedType, String removedType, String referencePredicate) {
		this.urlsEndpoint = targetBaseUrl.replaceAll("/+$", "") + "/admin/api/v1/pipeline/" + targetPipeline + "/ldes-client/urls";
		this.requestTimeout = requestTimeout;
		this.addedType = ResourceFactory.createResource(addedType);
		this.removedType = ResourceFactory.createResource(removedType);
		this.referencePredicate = ResourceFactory.createProperty(referencePredicate);
	}

	@Override
	public void accept(Model model) {
		final HttpRequest.Builder request;
		final String reference;
		if (model.contains(null, RDF.type, addedType)) {
			reference = getReference(model, addedType);
			request = HttpRequest.newBuilder(URI.create(urlsEndpoint))
					.header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString("{\"url\":\"" + reference.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}"));
		} else if (model.contains(null, RDF.type, removedType)) {
			reference = getReference(model, removedType);
			request = HttpRequest.newBuilder(URI.create(urlsEndpoint + "?url=" + URLEncoder.encode(reference, UTF_8))).DELETE();
		} else {
			throw new LdesClientUrlSyncException("Member is neither a %s nor a %s event".formatted(addedType, removedType));
		}
		final HttpRequest httpRequest = request.timeout(requestTimeout).build();
		send(httpRequest);
		log.debug("{} {} succeeded", httpRequest.method(), reference);
	}

	private String getReference(Model model, Resource type) {
		final Resource event = model.listSubjectsWithProperty(RDF.type, type).next();
		final Statement reference = event.getProperty(referencePredicate);
		if (reference == null) {
			throw new LdesClientUrlSyncException("Event %s has no %s".formatted(event, referencePredicate));
		}
		final RDFNode object = reference.getObject();
		return object.isLiteral() ? object.asLiteral().getLexicalForm() : object.toString();
	}

	private void send(HttpRequest request) {
		try {
			final HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() / 100 != 2) {
				throw new LdesClientUrlSyncException("%s %s answered %d: %s"
						.formatted(request.method(), request.uri(), response.statusCode(), response.body()));
			}
		} catch (IOException e) {
			throw new LdesClientUrlSyncException("%s %s failed: %s".formatted(request.method(), request.uri(), e.getMessage()));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new LdesClientUrlSyncException("%s %s was interrupted".formatted(request.method(), request.uri()));
		}
	}
}
