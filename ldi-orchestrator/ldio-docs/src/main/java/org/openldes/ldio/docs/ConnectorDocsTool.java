package org.openldes.ldio.docs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Checks or rewrites the generated docs in {@code <docs root>/}{@link ConnectorDocsGenerator#OUTPUT_DIRECTORY}.
 * Run by the build (exec-maven-plugin, {@code verify} phase), so it also runs with {@code -DskipTests}:
 * <ul>
 *     <li>{@code check} (default): fails when the committed files differ from the {@code @LdioConnector}
 *     declarations</li>
 *     <li>{@code update} (profile {@code generate-docs}): writes the files and deletes the ones no longer
 *     generated</li>
 * </ul>
 * Usage: {@code ConnectorDocsTool <check|update> <docs root>}
 */
public final class ConnectorDocsTool {
	static final String BASE_PACKAGE = "org.openldes.ldio";

	enum Mode {CHECK, UPDATE}

	private ConnectorDocsTool() {
	}

	public static void main(String[] args) throws IOException {
		if (args.length != 2) {
			throw new IllegalArgumentException("Usage: ConnectorDocsTool <check|update> <docs root>");
		}
		Mode mode = Mode.valueOf(args[0].toUpperCase(Locale.ROOT));
		Path docsRoot = Path.of(args[1]).toAbsolutePath().normalize();
		if (!Files.isDirectory(docsRoot.resolve("_ldio"))) {
			throw new IllegalArgumentException("Not the docs root (no _ldio directory): " + docsRoot);
		}

		Path outputDirectory = docsRoot.resolve(ConnectorDocsGenerator.OUTPUT_DIRECTORY);
		Map<String, String> generated = new ConnectorDocsGenerator(BASE_PACKAGE).generate();
		if (generated.isEmpty()) {
			throw new IllegalStateException("No @LdioConnector found under " + BASE_PACKAGE + ": are the connectors on the classpath?");
		}

		if (mode == Mode.UPDATE) {
			update(outputDirectory, generated);
			System.out.printf("Wrote %d docs files to %s%n", generated.size(), outputDirectory);
			return;
		}
		List<String> problems = check(outputDirectory, generated);
		if (!problems.isEmpty()) {
			throw new IllegalStateException("The docs in %s differ from the @LdioConnector declarations:%n  %s%nRegenerate them with:%n  %s"
					.formatted(outputDirectory, String.join("\n  ", problems), ConnectorDocsGenerator.REGENERATE_COMMAND));
		}
		System.out.printf("%d docs files in %s are up to date%n", generated.size(), outputDirectory);
	}

	/**
	 * @return one line per missing, out of date or no longer generated file; empty when up to date
	 */
	static List<String> check(Path outputDirectory, Map<String, String> generated) throws IOException {
		List<String> problems = new ArrayList<>();
		for (Map.Entry<String, String> file : generated.entrySet()) {
			Path path = outputDirectory.resolve(file.getKey());
			if (!Files.exists(path)) {
				problems.add("missing: " + file.getKey());
			} else if (!read(path).equals(file.getValue())) {
				problems.add("out of date: " + file.getKey());
			}
		}
		existingFiles(outputDirectory).stream()
				.filter(file -> !generated.containsKey(file))
				.forEach(file -> problems.add("no longer generated: " + file));
		return problems;
	}

	static void update(Path outputDirectory, Map<String, String> generated) throws IOException {
		for (String stale : existingFiles(outputDirectory)) {
			if (!generated.containsKey(stale)) {
				Files.delete(outputDirectory.resolve(stale));
			}
		}
		for (Map.Entry<String, String> file : generated.entrySet()) {
			Path path = outputDirectory.resolve(file.getKey());
			Files.createDirectories(path.getParent());
			Files.writeString(path, file.getValue(), StandardCharsets.UTF_8);
		}
	}

	private static List<String> existingFiles(Path outputDirectory) throws IOException {
		if (!Files.isDirectory(outputDirectory)) {
			return List.of();
		}
		try (Stream<Path> files = Files.walk(outputDirectory)) {
			return files.filter(Files::isRegularFile)
					.filter(path -> path.toString().endsWith(".md"))
					.map(path -> outputDirectory.relativize(path).toString().replace('\\', '/'))
					.sorted()
					.toList();
		}
	}

	/** Ignores CRLF line endings that git may introduce on Windows checkouts. */
	private static String read(Path path) throws IOException {
		return Files.readString(path, StandardCharsets.UTF_8).replace("\r\n", "\n");
	}
}
