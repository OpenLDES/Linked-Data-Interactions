package org.openldes.ldio.pipeline.initializer;

import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.PipelineService;
import org.openldes.ldio.pipeline.exception.PipelineException;
import org.openldes.ldio.pipeline.persistence.PipelineFileRepository;
import org.openldes.ldio.pipeline.template.PipelineParameterResolver;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;
import org.openldes.ldio.pipeline.template.PipelineTemplateService;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Initialises the pipelines stored in <code>orchestrator.directory</code>. Pipelines created from a template are stored
 * as a link to that template and are expanded from it here. Templates themselves are already loaded by then.
 */
@Service
public class FileStoredPipelineInitializer implements PipelineInitializer {
	private final Logger log = LoggerFactory.getLogger(FileStoredPipelineInitializer.class);
	private final PipelineService pipelineService;
	private final PipelineTemplateService templateService;
	private final PipelineParameterResolver parameterResolver;
	private final Map<File, PipelineConfigTO> storedPipelines;
	private final Map<File, PipelineTemplateLink> storedLinkedPipelines;

	public FileStoredPipelineInitializer(PipelineService pipelineService,
	                                     PipelineFileRepository repository,
	                                     PipelineTemplateService templateService,
	                                     PipelineParameterResolver parameterResolver) {
		this.pipelineService = pipelineService;
		this.templateService = templateService;
		this.parameterResolver = parameterResolver;
		this.storedPipelines = repository.getInactivePipelines();
		this.storedLinkedPipelines = repository.getInactiveLinkedPipelines();
	}

	@Override
	public String name() {
		return "File Stored Config Initializer";
	}

	@Override
	public List<PipelineConfig> initPipelines() {
		Stream<PipelineConfig> plain = storedPipelines.entrySet().stream()
				.map(stored -> initialise(stored.getKey(), () -> pipelineService.addPipeline(
						parameterResolver.resolve(stored.getValue(), Map.of()).toPipelineConfig(), stored.getKey())));
		Stream<PipelineConfig> linked = storedLinkedPipelines.entrySet().stream()
				.map(stored -> initialise(stored.getKey(), () -> templateService.createLinkedPipeline(stored.getValue(), stored.getKey())));
		return Stream.concat(plain, linked)
				.filter(Objects::nonNull)
				.toList();
	}

	private PipelineConfig initialise(File file, Supplier<PipelineConfig> initialisation) {
		try {
			return initialisation.get();
		} catch (PipelineException e) {
			log.error("File \"%s\": %s".formatted(file.getName(), e.getMessage()));
			return null;
		}
	}
}
