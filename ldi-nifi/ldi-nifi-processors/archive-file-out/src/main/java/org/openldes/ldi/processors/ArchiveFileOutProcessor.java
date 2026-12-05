package org.openldes.ldi.processors;

import org.openldes.ldi.timestampextractor.TimestampExtractor;
import org.openldes.ldi.timestampextractor.TimestampFromCurrentTimeExtractor;
import org.openldes.ldi.timestampextractor.TimestampFromPathExtractor;
import org.openldes.ldio.ArchiveFile;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;
import org.apache.nifi.annotation.documentation.CapabilityDescription;
import org.apache.nifi.annotation.documentation.Tags;
import org.apache.nifi.annotation.lifecycle.OnScheduled;
import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.flowfile.FlowFile;
import org.apache.nifi.processor.AbstractProcessor;
import org.apache.nifi.processor.ProcessContext;
import org.apache.nifi.processor.ProcessSession;
import org.apache.nifi.processor.Relationship;
import org.apache.nifi.processor.exception.ProcessException;
import org.openldes.ldi.processors.services.FlowManager;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.jena.query.Dataset;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

import static org.openldes.ldi.processors.config.ArchiveFileOutProperties.*;
import static org.openldes.ldi.processors.config.CommonProperties.DATA_SOURCE_FORMAT;
import static org.openldes.ldi.processors.config.CommonProperties.getDataSourceFormat;
import static org.openldes.ldi.processors.services.FlowManager.*;
import static org.apache.jena.rdf.model.ResourceFactory.createProperty;

@SuppressWarnings("java:S2160") // nifi handles equals/hashcode of processors
@Tags({ "ldes, openldes, archive, file" })
@CapabilityDescription("Writes members to a file archive.")
public class ArchiveFileOutProcessor extends AbstractProcessor {

	private TimestampExtractor timestampExtractor;
	private String archiveRootDir;

	@Override
	public Set<Relationship> getRelationships() {
		return Set.of(SUCCESS, FAILURE);
	}

	@Override
	public final List<PropertyDescriptor> getSupportedPropertyDescriptors() {
		return List.of(DATA_SOURCE_FORMAT, TIMESTAMP_PATH, ARCHIVE_ROOT_DIR);
	}

	@OnScheduled
	public void onScheduled(final ProcessContext context) {
		String timestampPath = getTimestampPath(context);
		timestampExtractor = timestampPath != null
				? new TimestampFromPathExtractor(createProperty(timestampPath))
				: new TimestampFromCurrentTimeExtractor();

		archiveRootDir = getArchiveRootDirectory(context);
	}

	@Override
	public void onTrigger(ProcessContext context, ProcessSession session) throws ProcessException {
		final FlowFile flowFile = session.get();
		try {
			archiveFile(context, session, flowFile);
		} catch (Exception e) {
			getLogger().error("Failed to write model to file in archive directory: {}", e.getMessage());
			session.transfer(flowFile, FAILURE);
		}
	}

	private void archiveFile(ProcessContext context, ProcessSession session, FlowFile flowFile) throws IOException {
		Lang dataSourceFormat = getDataSourceFormat(context);
		Dataset dataset = FlowManager.receiveDataAsDataset(session, flowFile, dataSourceFormat);
		if (!DatasetBridge.hasNamedGraphs(dataset)) {
			Model model = dataset.getDefaultModel();

			ArchiveFile archiveFile = ArchiveFile.from(model, timestampExtractor, archiveRootDir);
			Files.createDirectories(archiveFile.getDirectoryPath());
			RDFWriter.source(model).lang(Lang.TURTLE).output(archiveFile.getFilePath());

			sendRDFToRelation(session, flowFile, model, SUCCESS, dataSourceFormat);
			return;
		}

		ArchiveFile archiveFile = ArchiveFile.fromDataset(dataset, timestampExtractor, archiveRootDir);
		Files.createDirectories(archiveFile.getDirectoryPath());
		RDFWriter.source(dataset).lang(Lang.TRIG).output(archiveFile.getFilePath());

		FlowManager.sendDatasetToRelation(session, flowFile, dataset, SUCCESS, dataSourceFormat);
	}

}
