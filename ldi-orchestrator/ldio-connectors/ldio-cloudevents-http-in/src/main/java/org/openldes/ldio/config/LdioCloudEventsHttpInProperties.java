package org.openldes.ldio.config;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.ConfigPropertyMissingException;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

public final class LdioCloudEventsHttpInProperties {
	public static final String URL_KEY = "url";
	public static final String PAGE_PARAMETER = "page-parameter";
	public static final String START_PAGE = "start-page";
	public static final String PAGE_COMPLETE_HEADER = "page-complete-header";
	public static final String INTERVAL_KEY = "interval";
	public static final String ENVELOPE_CONTEXT = "envelope-context";
	public static final String ENVELOPE_EXTRA_CONTEXTS = "envelope-extra-contexts";
	public static final String MAX_JSONLD_CACHE_CAPACITY = "max-jsonld-cache-capacity";

	public static final String DEFAULT_PAGE_PARAMETER = "pagina";
	public static final long DEFAULT_START_PAGE = 1;
	public static final String DEFAULT_PAGE_COMPLETE_HEADER = "X-Page-Complete";
	public static final Duration DEFAULT_INTERVAL = Duration.ofMinutes(1);
	public static final int DEFAULT_MAX_JSONLD_CACHE_CAPACITY = 100;

	private final String pipelineName;
	private final String url;
	private final String pageParameter;
	private final long startPage;
	private final String pageCompleteHeader;
	private final Duration interval;
	private final Object envelopeContext;
	private final List<Object> extraContexts;
	private final int maxJsonLdCacheCapacity;

	@SuppressWarnings("java:S107")
	public LdioCloudEventsHttpInProperties(String pipelineName, String url, String pageParameter, long startPage,
										   String pageCompleteHeader, Duration interval, Object envelopeContext,
										   List<Object> extraContexts, int maxJsonLdCacheCapacity) {
		this.pipelineName = pipelineName;
		this.url = url;
		this.pageParameter = pageParameter;
		this.startPage = startPage;
		this.pageCompleteHeader = pageCompleteHeader;
		this.interval = interval;
		this.envelopeContext = envelopeContext;
		this.extraContexts = List.copyOf(extraContexts);
		this.maxJsonLdCacheCapacity = maxJsonLdCacheCapacity;
	}

	public static LdioCloudEventsHttpInProperties fromComponentProperties(ComponentProperties properties) {
		final String url = properties.getOptionalProperty(URL_KEY)
				.orElseThrow(() -> new ConfigPropertyMissingException(properties.getPipelineName(), properties.getComponentName(), URL_KEY));
		return new LdioCloudEventsHttpInProperties(
				properties.getPipelineName(),
				url,
				properties.getOptionalProperty(PAGE_PARAMETER).orElse(DEFAULT_PAGE_PARAMETER),
				properties.getOptionalProperty(START_PAGE).map(Long::parseLong).orElse(DEFAULT_START_PAGE),
				properties.getOptionalProperty(PAGE_COMPLETE_HEADER).orElse(DEFAULT_PAGE_COMPLETE_HEADER),
				properties.getOptionalProperty(INTERVAL_KEY).map(LdioCloudEventsHttpInProperties::parseInterval).orElse(DEFAULT_INTERVAL),
				properties.getOptionalProperty(ENVELOPE_CONTEXT).map(LdioCloudEventsHttpInProperties::toContext).orElse(null),
				properties.getPropertyList(ENVELOPE_EXTRA_CONTEXTS).stream().map(LdioCloudEventsHttpInProperties::toContext).toList(),
				properties.getOptionalInteger(MAX_JSONLD_CACHE_CAPACITY).orElse(DEFAULT_MAX_JSONLD_CACHE_CAPACITY));
	}

	private static Duration parseInterval(String interval) {
		try {
			return Duration.parse(interval);
		} catch (DateTimeParseException e) {
			throw new IllegalArgumentException(
					"Invalid config for '%s': this must be an ISO 8601 duration, e.g. PT1M, not '%s'".formatted(INTERVAL_KEY, interval), e);
		}
	}

	/**
	 * Inline JSON when the value starts with '{', an IRI for http(s) values; a file: IRI or a filesystem path is read
	 * now into an inline JSON object, so no file: IRI ever reaches the JSON-LD parser.
	 */
	private static Object toContext(String value) {
		final String trimmed = value.trim();
		if (trimmed.startsWith("{")) {
			return readJsonObject(new StringReader(trimmed), "inline context");
		}
		if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
			return trimmed;
		}
		final Path path = trimmed.startsWith("file:") ? Path.of(URI.create(trimmed)) : Path.of(trimmed);
		try (Reader reader = Files.newBufferedReader(path.toAbsolutePath(), StandardCharsets.UTF_8)) {
			return readJsonObject(reader, path.toString());
		} catch (IOException e) {
			throw new IllegalArgumentException("Context file %s cannot be read".formatted(path), e);
		}
	}

	private static JsonObject readJsonObject(Reader source, String description) {
		try (var reader = Json.createReader(source)) {
			return reader.readObject();
		} catch (JsonException | IllegalStateException e) {
			throw new IllegalArgumentException("The %s is not a JSON object".formatted(description), e);
		}
	}

	/**
	 * @return the url with the page parameter added, keeping any query parameters it already has
	 */
	public String pageUrl(long page) {
		final String parameter = URLEncoder.encode(pageParameter, StandardCharsets.UTF_8) + "=" + page;
		final int fragment = url.indexOf('#');
		final String base = fragment < 0 ? url : url.substring(0, fragment);
		if (!base.contains("?")) {
			return base + "?" + parameter;
		}
		return base.endsWith("?") || base.endsWith("&") ? base + parameter : base + "&" + parameter;
	}

	public String getPipelineName() {
		return pipelineName;
	}

	public String getUrl() {
		return url;
	}

	public String getPageParameter() {
		return pageParameter;
	}

	public long getStartPage() {
		return startPage;
	}

	public String getPageCompleteHeader() {
		return pageCompleteHeader;
	}

	public Duration getInterval() {
		return interval;
	}

	public Optional<Object> getEnvelopeContext() {
		return Optional.ofNullable(envelopeContext);
	}

	public List<Object> getExtraContexts() {
		return extraContexts;
	}

	public int getMaxJsonLdCacheCapacity() {
		return maxJsonLdCacheCapacity;
	}
}
