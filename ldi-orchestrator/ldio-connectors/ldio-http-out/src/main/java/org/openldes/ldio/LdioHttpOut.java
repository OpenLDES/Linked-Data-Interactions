package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.requestexecutor.valueobjects.PostRequest;
import org.openldes.ldi.requestexecutor.valueobjects.RequestHeader;
import org.openldes.ldi.requestexecutor.valueobjects.RequestHeaders;
import org.openldes.ldi.requestexecutor.valueobjects.Response;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.openldes.ldio.exceptions.HttpOutException;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;

import java.io.ByteArrayOutputStream;
import java.util.List;

public class LdioHttpOut implements LdiDatasetOutput {
	public static final String NAME = "Ldio:HttpOut";
	private static final Logger log = LoggerFactory.getLogger(LdioHttpOut.class);

	private final RequestExecutor requestExecutor;
	private final String targetURL;
	private final LdiRdfWriterProperties rdfWriterProperties;
	private final LdiRdfWriter ldiRdfWriter;
	private final boolean continueOnFail;

	public LdioHttpOut(RequestExecutor requestExecutor, String targetURL,
			LdiRdfWriterProperties rdfWriterProperties) {
		this(requestExecutor, targetURL, rdfWriterProperties, true);
	}

	/**
	 * @param continueOnFail when false, a non-2xx response that remains after the configured retries raises an
	 *                       {@link HttpOutException}, so the pipeline input can act on the failed delivery.
	 *                       When true, the failure is only logged.
	 */
	public LdioHttpOut(RequestExecutor requestExecutor, String targetURL,
			LdiRdfWriterProperties rdfWriterProperties, boolean continueOnFail) {
		this.requestExecutor = requestExecutor;
		this.targetURL = targetURL;
		this.rdfWriterProperties = rdfWriterProperties;
		this.ldiRdfWriter = LdiRdfWriter.getRdfWriter(rdfWriterProperties);
		this.continueOnFail = continueOnFail;
	}

	@Override
	public void accept(Model linkedDataModel) {
		if (!linkedDataModel.isEmpty()) {
			final ByteArrayOutputStream output = new ByteArrayOutputStream();
			ldiRdfWriter.writeToOutputStream(linkedDataModel, output);
			post(output);
		}
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		if (!dataset.isEmpty()) {
			final ByteArrayOutputStream output = new ByteArrayOutputStream();
			ldiRdfWriter.writeDatasetToOutputStream(dataset, output);
			post(output);
		}
	}

	private void post(ByteArrayOutputStream output) {
		final String contentType = rdfWriterProperties.getLang().getHeaderString();
		final RequestHeader requestHeader = new RequestHeader(HttpHeaders.CONTENT_TYPE, contentType);
		final PostRequest request = new PostRequest(targetURL, new RequestHeaders(List.of(requestHeader)), output.toByteArray());
		synchronized (requestExecutor) {
			Response response = requestExecutor.execute(request);
			if (response.isSuccess()) {
				log.debug("{} {} {}", request.getMethod(), request.getUrl(), response.getHttpStatus());
			} else {
				final String body = response.getBodyAsString().orElse(null);
				if (!continueOnFail) {
					throw new HttpOutException(response.getRequestedUrl(), response.getHttpStatus(), body);
				}
				log.atError().log("Failed to post model. The request url was {}. " +
								  "The http response obtained from the server has code {} and body \"{}\".",
						response.getRequestedUrl(), response.getHttpStatus(), body);
			}
		}
	}
}
