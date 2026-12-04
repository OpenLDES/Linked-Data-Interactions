package org.openldes.ldio;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.LdioObserver;
import io.micrometer.observation.ObservationRegistry;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.riot.RDFParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.file.Path;

public class LdioArchiveFileIn extends LdioInput {
	public static final String NAME = "Ldio:ArchiveFileIn";
	private final Logger log = LoggerFactory.getLogger(LdioArchiveFileIn.class);
	private final ArchiveFileCrawler archiveFileCrawler;
	private final Lang sourceFormat;
	private boolean paused = false;

	public LdioArchiveFileIn(String pipelineName, ComponentExecutor executor, ObservationRegistry observationRegistry, ApplicationEventPublisher applicationEventPublisher, ArchiveFileCrawler crawler, Lang source) {
		super(executor, null, LdioObserver.register(NAME, pipelineName, observationRegistry), applicationEventPublisher);
		this.archiveFileCrawler = crawler;
		this.sourceFormat = source;
		start();
		log.info("Starting with crawling the archive.");
		crawlArchive();
		log.info("Finished crawling the archive.");
	}


	@SuppressWarnings("java:S2273")
	public synchronized void crawlArchive() {
		archiveFileCrawler.streamArchiveFilePaths().forEach(file -> {
			while (paused) {
                try {
                    this.wait();
                } catch (InterruptedException e) {
					log.error("Thread interrupted: {}", e.getMessage());
                    Thread.currentThread().interrupt();
                }
            }
			final Lang quadFormat = quadFormatOf(file);
			if (quadFormat != null) {
				final Dataset dataset = DatasetBridge.createDataset();
				RDFParser.source(file).forceLang(quadFormat).parse(dataset);
				processDataset(dataset);
			} else {
				Model model = RDFParser.source(file).lang(sourceFormat).toModel();
				processModel(model);
			}
		});
	}

	/**
	 * @return the quad format to read the file in, so its named graphs are kept: the format of its extension, such as
	 * TriG for the <code>.trig</code> files that the file out writes for members with named graphs, or the configured
	 * source format for a file without a known extension. Null when the file is to be read as before, with the
	 * configured source format.
	 */
	private Lang quadFormatOf(Path file) {
		final Lang fileLang = RDFLanguages.pathnameToLang(file.toString());
		final Lang lang = fileLang != null ? fileLang : sourceFormat;
		return RDFLanguages.isQuads(lang) ? lang : null;
	}

	@Override
	public void shutdown() {
		this.paused = true;
	}
	@Override
	protected synchronized void resume() {
		this.paused = false;
		this.notifyAll();
	}

	@Override
	protected void pause() {
		this.paused = true;
	}
}
