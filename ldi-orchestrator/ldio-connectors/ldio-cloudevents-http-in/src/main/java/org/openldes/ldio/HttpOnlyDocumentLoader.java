package org.openldes.ldio;

import com.apicatalog.jsonld.JsonLdError;
import com.apicatalog.jsonld.JsonLdErrorCode;
import com.apicatalog.jsonld.document.Document;
import com.apicatalog.jsonld.loader.DocumentLoader;
import com.apicatalog.jsonld.loader.DocumentLoaderOptions;

import java.net.URI;

/**
 * Loads remote JSON-LD documents (contexts) only over http and https. A context taken from a feed could otherwise
 * reference <code>file:</code> or other-scheme contexts and make the parser read local files.
 */
public class HttpOnlyDocumentLoader implements DocumentLoader {
	private final DocumentLoader delegate;

	public HttpOnlyDocumentLoader(DocumentLoader delegate) {
		this.delegate = delegate;
	}

	@Override
	public Document loadDocument(URI url, DocumentLoaderOptions options) throws JsonLdError {
		final String scheme = url.getScheme();
		if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
			return delegate.loadDocument(url, options);
		}
		throw new JsonLdError(JsonLdErrorCode.LOADING_DOCUMENT_FAILED,
				"Only http and https JSON-LD documents are loaded, not: " + url);
	}
}
