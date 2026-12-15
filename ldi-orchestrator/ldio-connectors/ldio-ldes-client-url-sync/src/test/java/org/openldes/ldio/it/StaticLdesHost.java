package org.openldes.ldio.it;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hosts an LDES as static Turtle files from a directory, the way a plain web server would. Every file is served as
 * <code>text/turtle</code> with a short <code>max-age</code>, so a client polls it again and sees changes to the file.
 */
class StaticLdesHost implements AutoCloseable {
	private final Path root;
	private final HttpServer server;
	private final Map<String, AtomicInteger> requestCounts = new ConcurrentHashMap<>();

	StaticLdesHost(Path root, int port) throws IOException {
		this.root = root.toAbsolutePath().normalize();
		server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
		server.createContext("/", this::serve);
		server.start();
	}

	/**
	 * @param path the path of a file, relative to the root, e.g. <code>/data/bucket-1.ttl</code>
	 * @return the number of times the file was requested
	 */
	int requestCount(String path) {
		return requestCounts.getOrDefault(path, new AtomicInteger()).get();
	}

	/**
	 * Appends Turtle to a hosted file
	 *
	 * @param path   the path of the file, relative to the root
	 * @param turtle the Turtle to append
	 */
	void append(String path, String turtle) {
		try {
			Files.writeString(file(path), Files.readString(file(path)) + turtle);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void serve(HttpExchange exchange) throws IOException {
		try (exchange) {
			final String path = exchange.getRequestURI().getPath();
			requestCounts.computeIfAbsent(path, key -> new AtomicInteger()).incrementAndGet();
			final Path file = file(path);
			if (!"GET".equals(exchange.getRequestMethod()) || !file.startsWith(root) || !Files.isRegularFile(file)) {
				exchange.sendResponseHeaders(404, -1);
				return;
			}
			final byte[] body = Files.readAllBytes(file);
			exchange.getResponseHeaders().add("Content-Type", "text/turtle;charset=UTF-8");
			exchange.getResponseHeaders().add("Cache-Control", "public, max-age=1");
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream output = exchange.getResponseBody()) {
				output.write(body);
			}
		}
	}

	private Path file(String path) {
		return root.resolve(path.replaceFirst("^/+", "")).normalize();
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
