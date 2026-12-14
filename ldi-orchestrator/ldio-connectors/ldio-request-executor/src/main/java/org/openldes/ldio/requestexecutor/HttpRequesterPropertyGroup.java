package org.openldes.ldio.requestexecutor;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;
import org.openldes.ldio.connector.PropertyType;

import static org.openldes.ldio.requestexecutor.RequestExecutorProperties.*;

/**
 * The properties read by {@link LdioRequestExecutorSupplier}, for every connector that makes HTTP requests with it.
 * <p>
 * The auth properties are only required for their {@code auth.type}: {@link LdioRequestExecutorSupplier} checks that
 * itself, as the annotations can't express conditional requirements.
 */
@LdioPropertyGroup(
		id = "http-requester",
		description = "HTTP client: authentication, retries, rate limiting, timeouts and headers",
		properties = {
				@LdioProperty(name = AUTH_TYPE, type = PropertyType.ENUM,
						description = "The type of authentication required by the server",
						defaultValue = "NO_AUTH",
						example = "OAUTH2_CLIENT_CREDENTIALS",
						allowedValues = {"NO_AUTH", "API_KEY", "OAUTH2_CLIENT_CREDENTIALS"}),
				@LdioProperty(name = API_KEY, sensitive = true,
						description = "The api key when using auth.type 'API_KEY'",
						example = "myKey"),
				@LdioProperty(name = API_KEY_HEADER,
						description = "The header for the api key when using auth.type 'API_KEY'",
						defaultValue = LdioRequestExecutorSupplier.DEFAULT_API_KEY_HEADER,
						example = "X-API-KEY"),
				@LdioProperty(name = CLIENT_ID,
						description = "The client identifier when using auth.type 'OAUTH2_CLIENT_CREDENTIALS'",
						example = "myId"),
				@LdioProperty(name = CLIENT_SECRET, sensitive = true,
						description = "The client secret when using auth.type 'OAUTH2_CLIENT_CREDENTIALS'",
						example = "mySecret"),
				@LdioProperty(name = TOKEN_ENDPOINT,
						description = "The token endpoint when using auth.type 'OAUTH2_CLIENT_CREDENTIALS'",
						example = "http://localhost:8000/token",
						supportedValues = "HTTP and HTTPS urls"),
				@LdioProperty(name = AUTH_SCOPE,
						description = "The OAuth2 scope when using auth.type 'OAUTH2_CLIENT_CREDENTIALS'",
						example = "name:scope"),
				@LdioProperty(name = RETRIES_ENABLED, type = PropertyType.BOOLEAN,
						description = "Indicates if the http client should retry http requests when the server cannot be reached. 429 and 5xx responses are always retried",
						defaultValue = "true",
						example = "true"),
				@LdioProperty(name = MAX_RETRIES, type = PropertyType.INTEGER,
						description = "Max number of retries the http client should do when retries.enabled = true",
						defaultValue = "5",
						example = "100"),
				@LdioProperty(name = STATUSES_TO_RETRY,
						description = "Custom comma separated list of http status codes that can trigger a retry in the http client",
						example = "410,451",
						supportedValues = "Comma separated list of Integers"),
				@LdioProperty(name = RATE_LIMIT_ENABLED, type = PropertyType.BOOLEAN,
						description = "Indicates if the http client should limit http requests when calling the server",
						defaultValue = "false",
						example = "false"),
				@LdioProperty(name = RATE_LIMIT_LIMIT, type = PropertyType.INTEGER,
						description = "Limit of requests per rate-limit.period when rate-limit.enabled = true",
						defaultValue = "500",
						example = "100"),
				@LdioProperty(name = RATE_LIMIT_PERIOD, type = PropertyType.DURATION,
						description = "Period in which rate-limit.limit requests can be made when rate-limit.enabled = true",
						defaultValue = DEFAULT_RATE_LIMIT_PERIOD,
						example = "PT1H"),
				@LdioProperty(name = MAX_REQUESTS_PER_MINUTE, type = PropertyType.INTEGER,
						description = "Deprecated: use rate-limit.limit and rate-limit.period. When set, it replaces both",
						example = "100"),
				@LdioProperty(name = TIMEOUT_CONNECT, type = PropertyType.DURATION,
						description = "Maximum time to establish the connection with the server",
						defaultValue = "PT30S",
						example = "PT10S"),
				@LdioProperty(name = TIMEOUT_CONNECTION_REQUEST, type = PropertyType.DURATION,
						description = "Maximum time to wait for a free connection from the http client's connection pool",
						defaultValue = "PT1M",
						example = "PT30S"),
				@LdioProperty(name = TIMEOUT_SOCKET, type = PropertyType.DURATION,
						description = "Maximum time of inactivity while waiting for data from the server, e.g. for the response of a slow query",
						defaultValue = "PT5M",
						example = "PT15M"),
				@LdioProperty(name = HTTP_HEADERS, type = PropertyType.LIST,
						description = "Custom http headers, each with a key and a value",
						example = "key: role, value: developer",
						supportedValues = "List of key/value pairs")
		})
public final class HttpRequesterPropertyGroup {
	private HttpRequesterPropertyGroup() {
	}
}
