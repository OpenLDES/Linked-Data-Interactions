package org.openldes.ldi.processors;

import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.nifi.util.MockFlowFile;
import org.apache.nifi.util.TestRunner;
import org.apache.nifi.util.TestRunners;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openldes.ldi.processors.config.ArchiveFileInProperties.ARCHIVE_ROOT_DIR;
import static org.openldes.ldi.processors.services.FlowManager.FAILURE;
import static org.openldes.ldi.processors.services.FlowManager.SUCCESS;

class ArchiveFileInProcessorNamedGraphTest {

	@Test
	void archiveWithTurtleAndTrigFiles_isReadWithNamedGraphs(@TempDir Path archive) throws IOException {
		final Path day = Files.createDirectories(archive.resolve("2024/01/01"));
		Files.writeString(day.resolve("2024-01-01-00-00-00-000000000.ttl"),
				"<http://ex/a> <http://ex/p> \"turtle\" .");
		Files.writeString(day.resolve("2024-01-01-00-00-01-000000000.trig"), """
				<http://ex/b> <http://ex/p> "default" .
				<http://ex/b> { <http://ex/b> <http://ex/q> "named" . }
				""");
		final TestRunner testRunner = TestRunners.newTestRunner(ArchiveFileInProcessor.class);
		testRunner.setProperty(ARCHIVE_ROOT_DIR, archive.toString());

		testRunner.run();

		assertThat(testRunner.getFlowFilesForRelationship(FAILURE)).isEmpty();
		final List<MockFlowFile> flowFiles = testRunner.getFlowFilesForRelationship(SUCCESS);
		assertThat(flowFiles).hasSize(2);
		final Dataset fromTurtle = read(flowFiles.get(0));
		assertThat(fromTurtle.getDefaultModel().size()).isEqualTo(1);
		assertThat(fromTurtle.asDatasetGraph().listGraphNodes().hasNext()).isFalse();
		final Dataset fromTrig = read(flowFiles.get(1));
		assertThat(fromTrig.getDefaultModel().size()).isEqualTo(1);
		assertThat(fromTrig.getNamedModel("http://ex/b").size()).isEqualTo(1);
	}

	private static Dataset read(MockFlowFile flowFile) {
		return RDFParser.fromString(flowFile.getContent(), Lang.NQUADS).toDataset();
	}
}
