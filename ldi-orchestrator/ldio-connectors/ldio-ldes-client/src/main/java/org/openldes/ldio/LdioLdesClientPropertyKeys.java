package org.openldes.ldio;

import org.apache.jena.riot.Lang;

import java.time.Duration;

public class LdioLdesClientPropertyKeys {
	private LdioLdesClientPropertyKeys() {
	}

	// general properties
	public static final String URLS = "urls";
	public static final String SOURCE_FORMAT = "source-format";
	public static final Lang DEFAULT_SOURCE_FORMAT = Lang.TURTLE;

	public static final String USE_EXACTLY_ONCE_FILTER = "enable-exactly-once";

	// dynamic urls properties
	public static final String DYNAMIC_URLS = "dynamic-urls";
	public static final String AWAIT_NEW_URLS = "await-new-urls";
	public static final String URL_CHECK_TIMEOUT = "url-check-timeout";
	public static final Duration DEFAULT_URL_CHECK_TIMEOUT = Duration.ofSeconds(5);

	// version materialisation properties
	public static final String USE_VERSION_MATERIALISATION = "materialisation.enabled";
	public static final String USE_LATEST_STATE_FILTER = "materialisation.enable-latest-state";
}
