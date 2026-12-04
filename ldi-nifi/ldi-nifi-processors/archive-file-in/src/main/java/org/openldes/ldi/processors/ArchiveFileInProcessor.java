package org.openldes.ldi.processors;

import org.openldes.ldio.ArchiveFileCrawler;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.nifi.annotation.documentation.CapabilityDescription;
import org.apache.nifi.annotation.documentation.Tags;
import org.apache.nifi.annotation.lifecycle.OnScheduled;
import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.processor.AbstractProcessor;
import org.apache.nifi.processor.ProcessContext;
import org.apache.nifi.processor.ProcessSession;
import org.apache.nifi.processor.Relationship;
import org.apache.nifi.processor.exception.ProcessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.openldes.ldi.processors.services.FlowManager;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.query.Dataset;
import org.openldes.ldi.types.DatasetBridge;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;

import static org.openldes.ldi.processors.config.ArchiveFileInProperties.ARCHIVE_ROOT_DIR;
import static org.openldes.ldi.processors.config.ArchiveFileInProperties.getArchiveRootDirectory;
import static org.openldes.ldi.processors.config.CommonProperties.DATA_SOURCE_FORMAT;
import static org.openldes.ldi.processors.config.CommonProperties.getDataSourceFormat;
import static org.openldes.ldi.processors.services.FlowManager.*;

@SuppressWarnings("java:S2160") // nifi handles equals/hashcode of processors
@Tags({ "ldes, openldes, archive, file" })
@CapabilityDescription("Writes members to a file archive.")
public class ArchiveFileInProcessor extends AbstractProcessor {

	private final Logger log = LoggerFactory.getLogger(ArchiveFileInProcessor.class);

	private ArchiveFileCrawler archiveFileCrawler;

	/**
	 * The archive is traversed in one nifi run.
	 * Consecutive runs would return the same members.
	 * In the current setup, it is not possible to pause and continue the crawling.
	 */
	private boolean hasRun;

	@Override
	public Set<Relationship> getRelationships() {
		return Set.of(SUCCESS, FAILURE);
	}

	@Override
	public final List<PropertyDescriptor> getSupportedPropertyDescriptors() {
		return List.of(DATA_SOURCE_FORMAT, ARCHIVE_ROOT_DIR);
	}

	@OnScheduled
	public void onScheduled(final ProcessContext context) {
		hasRun = false;
		final Path archiveDir = Paths.get(getArchiveRootDirectory(context));
		archiveFileCrawler = new ArchiveFileCrawler(archiveDir);
	}

	@Override
	public void onTrigger(ProcessContext context, ProcessSession session) throws ProcessException {
		if (hasRun) {
			log.info("Archive already read, the processor can be turned off.");
			return;
		}
		log.info("Starting new read of full archive.");
		readArchive(context, session);
		hasRun = true;
	}

	private void readArchive(ProcessContext context, ProcessSession session) {
		try {
			final Lang dataSourceFormat = getDataSourceFormat(context);
			archiveFileCrawler.streamArchiveFilePaths().forEach(file -> {
				final Lang quadFormat = quadFormatOf(file, dataSourceFormat);
				if (quadFormat != null) {
					Dataset dataset = DatasetBridge.createDataset();
					RDFParser.source(file).forceLang(quadFormat).parse(dataset);
					FlowManager.sendDatasetToRelation(session, session.create(), dataset, SUCCESS, dataSourceFormat);
				} else {
					Model model = RDFParser.source(file).lang(dataSourceFormat).toModel();
					sendRDFToRelation(session, session.create(), model, SUCCESS, dataSourceFormat);
				}
			});
		} catch (Exception e) {
			getLogger().error("Failed to write model to file in archive directory: {}", e.getMessage());
			session.transfer(session.create(), FAILURE);
		}
	}

	/**
	 * @return the quad format to read the file in, so its named graphs are kept: the format of its extension, such as
	 * TriG for the <code>.trig</code> files that the archive file out writes for members with named graphs, or the data
	 * source format for a file without a known extension. Null when the file is to be read as before, with the data
	 * source format.
	 */
	private static Lang quadFormatOf(Path file, Lang dataSourceFormat) {
		final Lang fileLang = RDFLanguages.pathnameToLang(file.toString());
		final Lang lang = fileLang != null ? fileLang : dataSourceFormat;
		return RDFLanguages.isQuads(lang) ? lang : null;
	}

}
