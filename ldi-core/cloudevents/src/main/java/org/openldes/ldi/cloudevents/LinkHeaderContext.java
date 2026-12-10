package org.openldes.ldi.cloudevents;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts the JSON-LD context IRI from HTTP <code>Link</code> headers.
 */
public final class LinkHeaderContext {

	private static final Pattern LINK = Pattern.compile("<([^>]*)>([^<]*)");
	private static final Pattern REL = Pattern.compile(
			"(?:^|;)\\s*rel\\s*=\\s*(?:\"([^\"]*)\"|([^;\\s,]+))", Pattern.CASE_INSENSITIVE);
	static final String CONTEXT_REL = "http://www.w3.org/ns/json-ld#context";

	private LinkHeaderContext() {
	}

	public static Optional<String> contextIri(List<String> linkHeaderValues, String requestUrl) {
		if (linkHeaderValues == null) {
			return Optional.empty();
		}
		for (String header : linkHeaderValues) {
			Optional<String> target = contextTarget(header);
			if (target.isPresent()) {
				return resolve(requestUrl, target.get());
			}
		}
		return Optional.empty();
	}

	/** The target of the first link in the header with the JSON-LD context relation. */
	private static Optional<String> contextTarget(String header) {
		if (header == null) {
			return Optional.empty();
		}
		Matcher link = LINK.matcher(header);
		while (link.find()) {
			if (hasContextRel(link.group(2))) {
				return Optional.of(link.group(1).trim());
			}
		}
		return Optional.empty();
	}

	/** Whether the rel parameter of a link (quoted or not, possibly with several relation types) has the context one. */
	private static boolean hasContextRel(String linkParameters) {
		Matcher rel = REL.matcher(linkParameters);
		if (!rel.find()) {
			return false;
		}
		String value = rel.group(rel.group(1) != null ? 1 : 2);
		return Arrays.stream(value.trim().split("\\s+")).anyMatch(CONTEXT_REL::equalsIgnoreCase);
	}

	private static Optional<String> resolve(String requestUrl, String target) {
		try {
			final URI resolved = URI.create(requestUrl).resolve(target);
			final String scheme = resolved.getScheme();
			if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
				return Optional.of(resolved.toString());
			}
		} catch (IllegalArgumentException e) {
			// malformed target: no context
		}
		return Optional.empty();
	}
}
