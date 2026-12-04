package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.timestampextractor.TimestampExtractor;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;

import java.io.IOException;
import java.nio.file.Files;

@SuppressWarnings("java:S112")
public class LdioFileOut implements LdiDatasetOutput {
	public static final String NAME = "Ldio:FileOut";
	private final TimestampExtractor timestampExtractor;
	private final String archiveRootDir;

	public LdioFileOut(TimestampExtractor timestampExtractor, String archiveRootDir) {
		this.timestampExtractor = timestampExtractor;
		this.archiveRootDir = archiveRootDir;
	}

	@Override
	public void accept(Model model) {
		ArchiveFile archiveFile = ArchiveFile.from(model, timestampExtractor, archiveRootDir);
		try {
			Files.createDirectories(archiveFile.getDirectoryPath());
			LdiRdfWriter.getRdfWriter(new LdiRdfWriterProperties().withLang(Lang.TURTLE));
			RDFWriter.source(model).lang(Lang.TURTLE).output(archiveFile.getFilePath());
		} catch (IOException e) {
			throw new RuntimeException("Failed to write model to file in archive directory", e);
		}
	}

	/**
	 * Writes a member with named graphs as a TriG file
	 */
	@Override
	public void acceptDataset(Dataset dataset) {
		ArchiveFile archiveFile = ArchiveFile.fromDataset(dataset, timestampExtractor, archiveRootDir);
		try {
			Files.createDirectories(archiveFile.getDirectoryPath());
			RDFWriter.source(dataset).lang(Lang.TRIG).output(archiveFile.getFilePath());
		} catch (IOException e) {
			throw new RuntimeException("Failed to write dataset to file in archive directory", e);
		}
	}

}
