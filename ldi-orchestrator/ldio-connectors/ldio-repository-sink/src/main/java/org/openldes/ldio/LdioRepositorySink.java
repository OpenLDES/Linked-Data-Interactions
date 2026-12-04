package org.openldes.ldio;

import org.openldes.ldi.RepositorySink;
import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.query.DatasetFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.riot.RDFWriterBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.openldes.ldio.ObserveConfiguration.ERROR_TEMPLATE;
import static java.util.concurrent.Executors.newSingleThreadScheduledExecutor;

public class LdioRepositorySink implements LdiDatasetOutput {
	public static final String NAME = "Ldio:RepositorySink";
	private static final Logger log = LoggerFactory.getLogger(LdioRepositorySink.class);
	private ScheduledExecutorService scheduledExecutorService;
	private final int batchSize;
	private final int batchTimeout;
	private final RepositorySink sink;
	private final List<Dataset> membersToCommit;

	public LdioRepositorySink(RepositorySink sink, int batchSize, int batchTimeout) {
		this.sink = sink;
		this.batchSize = batchSize;
		this.batchTimeout = batchTimeout;
		this.membersToCommit = new ArrayList<>();
	}

	@Override
	public void accept(Model model) {
		acceptDataset(DatasetBridge.toDataset(model));
	}

	@Override
	public void acceptDataset(Dataset dataset) {
		membersToCommit.add(dataset);
		if (membersToCommit.size() >= batchSize) {
			sendToSink();
			resetExecutor();
		}
	}

	public void start() {
		scheduledExecutorService = newSingleThreadScheduledExecutor();
		scheduledExecutorService.scheduleAtFixedRate(this::sendToSink, batchTimeout, batchTimeout, TimeUnit.MILLISECONDS);
	}

	public void shutdown() {
		scheduledExecutorService.shutdown();
		sink.shutdown();
	}

	public synchronized void sendToSink() {
		if (!membersToCommit.isEmpty()) {
			final List<Dataset> members = List.copyOf(membersToCommit);
			membersToCommit.clear();
			try {
				if (members.stream().anyMatch(DatasetBridge::hasNamedGraphs)) {
					sink.processDatasets(members);
				} else {
					sink.process(members.stream().map(Dataset::getDefaultModel).toList());
				}
			} catch (Exception e) {
				handleException(e, members);
			}
		}
	}

	private void handleException(Throwable throwable, List<Dataset> failedMembers) {
		log.atError().log(ERROR_TEMPLATE, "sendToMaterialiser", throwable.getMessage());
		if (failedMembers.stream().noneMatch(DatasetBridge::hasNamedGraphs)) {
			final Model uncommitedMembersModel = ModelFactory.createDefaultModel();
			failedMembers.stream().map(Dataset::getDefaultModel).forEach(uncommitedMembersModel::add);
			writeUncommittedMembers("ttl", RDFWriter.source(uncommitedMembersModel).lang(Lang.TURTLE));
		} else {
			final Dataset uncommittedMembersDataset = DatasetFactory.create();
			failedMembers.forEach(member -> member.asDatasetGraph().find()
					.forEachRemaining(uncommittedMembersDataset.asDatasetGraph()::add));
			writeUncommittedMembers("trig", RDFWriter.source(uncommittedMembersDataset).lang(Lang.TRIG));
		}
	}

	private void writeUncommittedMembers(String fileExtension, RDFWriterBuilder writer) {
		final File materialisationFolder = new File("materialisation");
		if (materialisationFolder.exists() || materialisationFolder.mkdir()) {
			final String fileName = "uncommitted-members-%s.%s".formatted(ZonedDateTime.now().toEpochSecond(), fileExtension);
			final File uncommittedMembersFile = new File(materialisationFolder, fileName);
			writer.output(uncommittedMembersFile.getPath());
			log.atError().log("Uncommitted members can be found in file: {}", uncommittedMembersFile.getAbsolutePath());
		} else {
			final String uncommittedMembers = writer.asString();
			log.atError().log("Unable to commit the following members: \n {}", uncommittedMembers);
		}
	}

	private void resetExecutor() {
		scheduledExecutorService.shutdown();
		start();
	}
}
