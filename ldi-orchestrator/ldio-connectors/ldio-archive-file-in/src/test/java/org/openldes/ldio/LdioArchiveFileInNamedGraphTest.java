package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RDFWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.timestampextractor.TimestampFromCurrentTimeExtractor;
import org.springframework.context.ApplicationEventPublisher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * Reads back an archive as the file out writes it: a Turtle file for a member without named graphs, and a TriG file
 * for a member with named graphs.
 */
class LdioArchiveFileInNamedGraphTest {

	@Test
	void archiveWithTurtleAndTrigFiles_isReadWithNamedGraphs(@TempDir Path archiveRoot) throws IOException {
		final Model plainMember = RDFParser.fromString("""
				@prefix ex: <http://ex/> .
				ex:a ex:p "turtle" .
				""", Lang.TURTLE).toModel();
		final Dataset namedGraphMember = RDFParser.fromString("""
				@prefix ex: <http://ex/> .
				ex:b ex:p "default" .
				ex:b { ex:b ex:q "named" . }
				""", Lang.TRIG).toDataset();
		write(ArchiveFile.from(plainMember, new TimestampFromCurrentTimeExtractor(), archiveRoot.toString()),
				RDFWriter.source(plainMember).lang(Lang.TURTLE));
		write(ArchiveFile.fromDataset(namedGraphMember, new TimestampFromCurrentTimeExtractor(), archiveRoot.toString()),
				RDFWriter.source(namedGraphMember).lang(Lang.TRIG));

		final List<Model> models = new ArrayList<>();
		final List<Dataset> datasets = new ArrayList<>();
		final ComponentExecutor executor = new ComponentExecutor() {
			@Override
			public void transformLinkedData(Model linkedDataModel) {
				models.add(linkedDataModel);
			}

			@Override
			public void transformDataset(Dataset dataset) {
				datasets.add(dataset);
			}
		};
		// Turtle is the configured source format, as for an archive written by the file out.
		// The archive is crawled when the input is created.
		new LdioArchiveFileIn("archive-test", executor, ObservationRegistry.NOOP, mock(ApplicationEventPublisher.class),
				new ArchiveFileCrawler(archiveRoot), Lang.TURTLE);

		assertEquals(1, models.size());
		assertEquals(1, models.getFirst().size());
		assertEquals(1, datasets.size());
		assertEquals(1, datasets.getFirst().getDefaultModel().size());
		assertEquals(1, datasets.getFirst().getNamedModel("http://ex/b").size());
	}

	private static void write(ArchiveFile archiveFile, org.apache.jena.riot.RDFWriterBuilder writer) throws IOException {
		Files.createDirectories(archiveFile.getDirectoryPath());
		writer.output(archiveFile.getFilePath());
	}
}
