package org.openldes.ldio;

import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFLanguages;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.openldes.ldio.LdioArchiveFileIn.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.INPUT,
		adapter = AdapterUsage.NONE,
		description = "Reads all RDF files of an archive directory (e.g. one written by Ldio:FileOut), in lexical order, when the pipeline starts.",
		properties = {
				@LdioProperty(name = LdioArchiveFileInConnector.ARCHIVE_ROOT_DIR_PROP, required = true,
						description = "Root directory of the archive",
						example = "/ldio/archive"),
				@LdioProperty(name = LdioArchiveFileInConnector.SOURCE_FORMAT,
						description = "RDF format of the files. Without it, the format is derived from each file's extension",
						example = "N-QUADS",
						supportedValues = "Any language name supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax)")
		})
public class LdioArchiveFileInConnector implements LdioInputConfigurator {
	public static final String ARCHIVE_ROOT_DIR_PROP = "archive-root-dir";
	public static final String SOURCE_FORMAT = "source-format";

	private final ObservationRegistry observationRegistry;

	public LdioArchiveFileInConnector(ObservationRegistry observationRegistry) {
		this.observationRegistry = observationRegistry;
	}

	@Override
	public LdioInput configure(LdiAdapter adapter,
	                           ComponentExecutor executor,
	                           ApplicationEventPublisher applicationEventPublisher,
	                           ComponentProperties config) {
		ArchiveFileCrawler archiveFileCrawler = new ArchiveFileCrawler(getArchiveDirectoryPath(config));
		Lang hintLang = getSourceFormat(config);
		String pipelineName = config.getPipelineName();

		return new LdioArchiveFileIn(pipelineName, executor, observationRegistry, applicationEventPublisher, archiveFileCrawler, hintLang);
	}

	private Path getArchiveDirectoryPath(ComponentProperties config) {
		String directory = config.getProperty(ARCHIVE_ROOT_DIR_PROP);
		return Paths.get(directory);
	}

	private Lang getSourceFormat(ComponentProperties config) {
		return config.getOptionalProperty(SOURCE_FORMAT)
				.map(RDFLanguages::nameToLang)
				.orElse(null);
	}
}
