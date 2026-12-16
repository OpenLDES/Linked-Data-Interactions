package org.openldes.ldio.docs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectorDocsToolTest {
	private static final Map<String, String> GENERATED = Map.of(
			"connectors/a.md", "a\nline 2\n",
			"groups/g.md", "g\n");

	@TempDir
	Path output;

	@Test
	void checkReportsMissingOutOfDateAndStaleFiles() throws IOException {
		write("connectors/a.md", "old\n");
		write("connectors/removed.md", "x\n");

		assertThat(ConnectorDocsTool.check(output, GENERATED)).containsExactlyInAnyOrder(
				"out of date: connectors/a.md",
				"missing: groups/g.md",
				"no longer generated: connectors/removed.md");
	}

	@Test
	void checkIgnoresCrlfLineEndings() throws IOException {
		write("connectors/a.md", "a\r\nline 2\r\n");
		write("groups/g.md", "g\r\n");

		assertThat(ConnectorDocsTool.check(output, GENERATED)).isEmpty();
	}

	@Test
	void updateWritesFilesAndDeletesStaleOnes() throws IOException {
		write("connectors/a.md", "old\n");
		write("connectors/removed.md", "x\n");

		ConnectorDocsTool.update(output, GENERATED);

		assertThat(ConnectorDocsTool.check(output, GENERATED)).isEmpty();
		assertThat(output.resolve("connectors/removed.md")).doesNotExist();
	}

	@Test
	void checkOfMissingOutputDirectoryReportsEveryFile() throws IOException {
		assertThat(ConnectorDocsTool.check(output.resolve("absent"), GENERATED)).hasSize(2);
	}

	private void write(String file, String content) throws IOException {
		Path path = output.resolve(file);
		Files.createDirectories(path.getParent());
		Files.writeString(path, content);
	}
}
