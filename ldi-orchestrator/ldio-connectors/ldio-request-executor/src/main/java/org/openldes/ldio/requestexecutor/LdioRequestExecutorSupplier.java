package org.openldes.ldio.requestexecutor;

import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.requestexecutor.executor.ratelimiter.RateLimiterConfig;
import org.openldes.ldi.requestexecutor.executor.retry.RetryConfig;
import org.openldes.ldi.requestexecutor.services.RequestExecutorDecorator;
import org.openldes.ldi.requestexecutor.services.RequestExecutorFactory;
import org.openldes.ldi.requestexecutor.valueobjects.AuthStrategy;
import org.openldes.ldi.requestexecutor.valueobjects.HttpTimeouts;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.retry.Retry;
import org.apache.http.Header;
import org.apache.http.message.BasicHeader;

import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.openldes.ldi.requestexecutor.valueobjects.AuthStrategy.NO_AUTH;
import static org.openldes.ldio.requestexecutor.RequestExecutorProperties.*;
import static org.apache.commons.lang3.ObjectUtils.isNotEmpty;

/**
 * Creates a RequestExecutor based on the config provided using LDIO
 * ComponentProperties.
 */
public class LdioRequestExecutorSupplier {

    public static final String DEFAULT_API_KEY_HEADER = "X-API-KEY";

    private final RequestExecutorFactory requestExecutorFactory;

    public LdioRequestExecutorSupplier() {
        this(new RequestExecutorFactory());
    }

    public LdioRequestExecutorSupplier(RequestExecutorFactory requestExecutorFactory) {
        this.requestExecutorFactory = requestExecutorFactory;
    }

    public RequestExecutor getRequestExecutor(ComponentProperties props) {
        final RequestExecutor baseRequestExecutor = getBaseRequestExecutor(props);
        Retry retry = getRetry(props);
        RateLimiter rateLimiter = getRateLimiter(props);
        return RequestExecutorDecorator.decorate(baseRequestExecutor).with(retry).with(rateLimiter).get();
    }

    private RateLimiter getRateLimiter(ComponentProperties props) {
        boolean rateLimitEnabled = props.getOptionalBoolean(RATE_LIMIT_ENABLED).orElse(Boolean.FALSE);
        if (!rateLimitEnabled) {
            return null;
        }

        return props.getOptionalInteger(MAX_REQUESTS_PER_MINUTE)
                .map(maxRequestsPerMinute -> RateLimiterConfig.limitPerMinute(maxRequestsPerMinute).getRateLimiter())
                .orElseGet(() -> {
                    final String period = props.getOptionalProperty(RATE_LIMIT_PERIOD).orElse(DEFAULT_RATE_LIMIT_PERIOD);
                    final int limit = props.getOptionalInteger(RATE_LIMIT_LIMIT).orElse(500);
                    return RateLimiterConfig.limitForPeriod(limit, period).getRateLimiter();
                });
    }

    private Retry getRetry(ComponentProperties props) {
        boolean retriesEnabled = props.getOptionalBoolean(RETRIES_ENABLED).orElse(Boolean.TRUE);
        if (retriesEnabled) {
            int maxRetries = props.getOptionalInteger(MAX_RETRIES).orElse(5);
            List<Integer> statusesToRetry = props.getOptionalProperty(STATUSES_TO_RETRY)
                    .map(csv -> Stream.of(csv.split(",")).map(String::trim).map(Integer::parseInt).toList())
                    .orElse(new ArrayList<>());
            return RetryConfig.of(maxRetries, statusesToRetry).getRetry();
        } else {
            return null;
        }
    }

    /**
     * Creates a RequestExecutor with the configured authentication and headers, but without retries and rate
     * limiting, and with the given timeouts instead of the configured ones. It is meant for short checks that a caller
     * waits for: those must not wait for retries, nor use the request budget of the rate limiter.
     *
     * @param props    the component properties with the authentication and header config
     * @param timeouts the timeouts to apply to every request
     */
    public RequestExecutor getRequestExecutorWithoutRetriesAndRateLimit(ComponentProperties props, HttpTimeouts timeouts) {
        return getBaseRequestExecutor(props, timeouts);
    }

    private RequestExecutor getBaseRequestExecutor(ComponentProperties componentProperties) {
        return getBaseRequestExecutor(componentProperties, getTimeouts(componentProperties));
    }

    private RequestExecutor getBaseRequestExecutor(ComponentProperties componentProperties, HttpTimeouts timeouts) {
        Optional<AuthStrategy> authentication = AuthStrategy
                .from(componentProperties.getOptionalProperty(AUTH_TYPE).orElse(NO_AUTH.name()));
        final List<Header> headers = getHttpHeaders(componentProperties);

        if (authentication.isPresent()) {
            return switch (authentication.get()) {
                case NO_AUTH -> requestExecutorFactory.createNoAuthExecutor(headers, timeouts);
                case API_KEY -> {
                    String apiKeyHeader = componentProperties
                            .getOptionalProperty(API_KEY_HEADER)
                            .orElse(DEFAULT_API_KEY_HEADER);
                    String apiKey = componentProperties.getProperty(API_KEY);

                    List<Header> headersWithApiKey = new ArrayList<>(headers);
                    headersWithApiKey.add(new BasicHeader(apiKeyHeader, apiKey));
                    yield requestExecutorFactory.createNoAuthExecutor(headersWithApiKey, timeouts);
                }
                case OAUTH2_CLIENT_CREDENTIALS -> requestExecutorFactory.createClientCredentialsExecutor(
                        headers,
                        componentProperties.getProperty(CLIENT_ID),
                        componentProperties.getProperty(CLIENT_SECRET),
                        componentProperties.getProperty(TOKEN_ENDPOINT),
                        componentProperties.getOptionalProperty(AUTH_SCOPE).orElse(null),
                        timeouts);
            };
        }
        throw new UnsupportedOperationException("Requested authentication not available: "
                + componentProperties.getOptionalProperty(AUTH_TYPE).orElse("No auth type provided"));
    }

    private HttpTimeouts getTimeouts(ComponentProperties props) {
        return new HttpTimeouts(
                getDuration(props, TIMEOUT_CONNECT, HttpTimeouts.DEFAULT_CONNECT_TIMEOUT),
                getDuration(props, TIMEOUT_CONNECTION_REQUEST, HttpTimeouts.DEFAULT_CONNECTION_REQUEST_TIMEOUT),
                getDuration(props, TIMEOUT_SOCKET, HttpTimeouts.DEFAULT_SOCKET_TIMEOUT));
    }

    private Duration getDuration(ComponentProperties props, String key, Duration defaultValue) {
        return props.getOptionalProperty(key)
                .map(value -> {
                    try {
                        return Duration.parse(value);
                    } catch (DateTimeParseException e) {
                        throw new IllegalArgumentException(
                                "Invalid config for the property '%s': this must be a valid ISO 8601 duration, e.g. PT30S".formatted(key), e);
                    }
                })
                .orElse(defaultValue);
    }

    private List<Header> getHttpHeaders(ComponentProperties componentProperties) {
        final ComponentProperties headers = componentProperties.extractNestedProperties(HTTP_HEADERS);
        final List<Header> result = new ArrayList<>();
        for (int i = 0; isNotEmpty(headers.extractNestedProperties(String.valueOf(i)).getConfig()); i++) {
            ComponentProperties headerProperties = headers.extractNestedProperties(String.valueOf(i));
            BasicHeader basicHeader = new BasicHeader(
                    headerProperties.getProperty(HTTP_HEADERS_KEY),
                    headerProperties.getProperty(HTTP_HEADERS_VALUE)
            );
            result.add(basicHeader);
        }
        return result;
    }

}
