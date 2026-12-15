package org.openldes.ldio.it;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;

/**
 * Serves a MockMvc setup over real HTTP, so a component that makes its own HTTP calls, like Ldio:LdesClientUrlSync,
 * can reach the admin API of LDIO without starting the whole application
 */
class MockMvcHttpServer implements AutoCloseable {
	private final HttpServer server;

	MockMvcHttpServer(MockMvc mockMvc) throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", exchange -> handle(mockMvc, exchange));
		server.start();
	}

	String baseUrl() {
		return "http://localhost:" + server.getAddress().getPort();
	}

	private static void handle(MockMvc mockMvc, HttpExchange exchange) throws IOException {
		try (exchange) {
			final MockHttpServletRequestBuilder request = MockMvcRequestBuilders
					.request(HttpMethod.valueOf(exchange.getRequestMethod()), URI.create(exchange.getRequestURI().toString()))
					.content(exchange.getRequestBody().readAllBytes());
			final String contentType = exchange.getRequestHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
			if (contentType != null) {
				request.contentType(contentType);
			}
			final MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
			final byte[] body = response.getContentAsByteArray();
			if (response.getContentType() != null) {
				exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, response.getContentType());
			}
			exchange.sendResponseHeaders(response.getStatus(), body.length == 0 ? -1 : body.length);
			if (body.length > 0) {
				try (OutputStream output = exchange.getResponseBody()) {
					output.write(body);
				}
			}
		} catch (Exception e) {
			throw new IOException(e);
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
