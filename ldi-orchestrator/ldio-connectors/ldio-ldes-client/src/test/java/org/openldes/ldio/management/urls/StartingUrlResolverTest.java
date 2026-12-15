package org.openldes.ldio.management.urls;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.apache.jena.riot.Lang;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.requestexecutor.services.RequestExecutorFactory;
import org.openldes.ldi.requestexecutor.valueobjects.HttpTimeouts;

import java.time.Duration;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartingUrlResolverTest {
	private static final WireMockServer server = new WireMockServer(options().dynamicPort());
	private static final Duration TIMEOUT = Duration.ofSeconds(1);
	private StartingUrlResolver resolver;

	@BeforeAll
	static void startServer() {
		server.start();
	}

	@AfterAll
	static void stopServer() {
		server.stop();
	}

	@BeforeEach
	void setUp() {
		server.resetAll();
		final var requestExecutor = new RequestExecutorFactory(false)
				.createNoAuthExecutor(List.of(), new HttpTimeouts(TIMEOUT, TIMEOUT, TIMEOUT));
		resolver = new StartingUrlResolver(requestExecutor, Lang.TURTLE, TIMEOUT);
	}

	@Test
	void when_UrlRedirectsToATreeNode_then_TheTreeNodeUrlIsReturned() {
		server.stubFor(get(urlEqualTo("/bucket")).willReturn(aResponse()
				.withStatus(302).withHeader("Location", server.baseUrl() + "/bucket/page-1")));
		server.stubFor(get(urlEqualTo("/bucket/page-1")).willReturn(aResponse()
				.withStatus(200)
				.withHeader("Content-Type", "text/turtle")
				.withBody("<%s/bucket/page-1> a <https://w3id.org/tree#Node> .".formatted(server.baseUrl()))));

		assertThat(resolver.resolve(server.baseUrl() + "/bucket")).isEqualTo(server.baseUrl() + "/bucket/page-1");
	}

	@Test
	void when_UrlReturnsAnError_then_ThrowException() {
		server.stubFor(get(urlEqualTo("/missing")).willReturn(aResponse().withStatus(404)));

		assertThatThrownBy(() -> resolver.resolve(server.baseUrl() + "/missing"))
				.isInstanceOf(UnresolvableUrlException.class)
				.hasMessageContaining("/missing");
	}

	@Test
	void when_UrlIsNoTreeNode_then_ThrowException() {
		server.stubFor(get(urlEqualTo("/no-tree")).willReturn(aResponse()
				.withStatus(200)
				.withHeader("Content-Type", "text/turtle")
				.withBody("<http://example.org/a> a <http://example.org/Thing> .")));

		assertThatThrownBy(() -> resolver.resolve(server.baseUrl() + "/no-tree"))
				.isInstanceOf(UnresolvableUrlException.class);
	}

	@Test
	void when_RedirectsTakeLongerThanTheTimeoutAltogether_then_ThrowException() {
		// every request stays within the timeout, but the whole check does not
		for (int i = 1; i <= 3; i++) {
			server.stubFor(get(urlEqualTo("/slow-" + i)).willReturn(aResponse()
					.withFixedDelay(600).withStatus(302).withHeader("Location", server.baseUrl() + "/slow-" + (i + 1))));
		}

		final long start = System.nanoTime();
		assertThatThrownBy(() -> resolver.resolve(server.baseUrl() + "/slow-1"))
				.isInstanceOf(UnresolvableUrlException.class)
				.hasMessageContaining("no answer within");
		assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
	}
}
