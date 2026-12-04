package org.openldes.ldio.pipeline.persistence;

import org.openldes.ldio.pipeline.OrchestratorConfig;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.exception.PipelineAlreadyExistsException;
import org.openldes.ldio.pipeline.exception.PipelineParsingException;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.openldes.ldio.pipeline.web.dto.PipelineConfigTO.fromPipelineConfig;
import static java.util.Optional.ofNullable;

@Service
public class PipelineFileRepository implements PipelineRepository {
	public static final String EXTENSION_YML = ".yml";
	public static final String EXTENSION_YAML = ".yaml";
	private static final String TEMPLATE_FIELD = "template";
	private static final String INPUT_FIELD = "input";
	private final Logger log = LoggerFactory.getLogger(PipelineFileRepository.class);
	private final Map<String, SavedPipeline> activePipelines;
	private boolean persistenceEnabled;
	private File directory;
	private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
	private final ObjectWriter writer = mapper.writer(new DefaultPrettyPrinter());
	private final ObjectReader reader = mapper.readerFor(PipelineConfig.class);

	public PipelineFileRepository(OrchestratorConfig config) {
		activePipelines = new HashMap<>();
		if (config.getDirectory() != null) {
			persistenceEnabled = true;
			directory = new File(config.getDirectory());
			directory.mkdirs();
		}
	}

	@Override
	public List<PipelineConfigTO> getActivePipelines() {
		return activePipelines.values().stream().map(SavedPipeline::pipelineConfig).toList();
	}

	@Override
	public Optional<PipelineConfigTO> getActivePipeline(String pipelineName) {
		return ofNullable(activePipelines.get(pipelineName)).map(SavedPipeline::pipelineConfig);
	}

	/**
	 * Retrieves a map of inactive pipelines. Pipelines created from a template are not included, see
	 * {@link #getInactiveLinkedPipelines()}.
	 *
	 * @return A map where the keys are File objects representing the persisted files of the pipelines,
	 * and the values are PipelineConfigTO objects representing the pipeline configurations.
	 */
	public Map<File, PipelineConfigTO> getInactivePipelines() {
		return readStoredFiles(node -> isLink(node) ? null : mapper.convertValue(node, PipelineConfigTO.class))
				.entrySet()
				.stream()
				.filter(entry -> !exists(entry.getValue().name()))
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	/**
	 * Retrieves the stored pipelines that were created from a template: files with only <code>template</code> and
	 * <code>parameters</code>.
	 *
	 * @return A map of persisted file to template link
	 */
	public Map<File, PipelineTemplateLink> getInactiveLinkedPipelines() {
		return readStoredFiles(node -> isLink(node) ? mapper.convertValue(node, PipelineTemplateLink.class) : null);
	}

	@Override
	public void activateNewPipeline(PipelineConfig pipeline, PipelineTemplateLink link) {
		if (persistenceEnabled) {
			persistPipelineToFile(pipeline, link);
		} else {
			if (exists(pipeline.getName())) {
				throw new PipelineAlreadyExistsException(pipeline.getName());
			}
			activePipelines.put(pipeline.getName(), new SavedPipeline(fromPipelineConfig(pipeline), null, link));
		}

	}

	@Override
	public void activateExistingPipeline(PipelineConfig pipeline, File persistedFile, PipelineTemplateLink link) {
		if (exists(pipeline.getName())) {
			throw new PipelineAlreadyExistsException(pipeline.getName());
		}
		activePipelines.put(pipeline.getName(), new SavedPipeline(fromPipelineConfig(pipeline), persistedFile, link));
	}

	@Override
	public Optional<PipelineTemplateLink> getTemplateLink(String pipelineName) {
		return ofNullable(activePipelines.get(pipelineName)).map(SavedPipeline::link);
	}

	@Override
	public List<String> getPipelinesLinkedTo(String template) {
		return activePipelines.entrySet().stream()
				.filter(entry -> entry.getValue().link() != null && entry.getValue().link().template().equals(template))
				.map(Map.Entry::getKey)
				.sorted()
				.toList();
	}

	/**
	 * Deletes a pipeline given its name.
	 *
	 * @param pipelineName The name of the pipeline to be deleted.
	 * @return A boolean indicating whether the deletion was successful.
	 *         Returns true if the pipeline was found and successfully deleted,
	 *         false if the pipeline was not found or could not be deleted due to an IOException.
	 */
	@Override
	public boolean delete(String pipelineName) {
		return ofNullable(activePipelines.get(pipelineName))
				.map(savedPipeline -> {
					activePipelines.remove(pipelineName);
					if (persistenceEnabled) {
						try {
							Files.delete(savedPipeline.file.toPath());
							return true;
						} catch (IOException e) {
							return false;
						}
					}
					return true;
				}).orElse(false);
	}

	@Override
	public boolean exists(String pipeline) {
		return activePipelines.containsKey(pipeline);
	}

	protected PipelineConfigTO readConfigFile(Path path) throws PipelineParsingException {
		try {
			return reader.readValue(path.toFile(), PipelineConfigTO.class);
		} catch (IOException e) {
			throw new PipelineParsingException(path.getFileName().toString());
		}
	}

	/**
	 * Reads every pipeline file directly in the directory (subdirectories such as <code>templates/</code> are skipped).
	 *
	 * @param converter converts the parsed file; returning <code>null</code> leaves the file out
	 */
	private <T> Map<File, T> readStoredFiles(Function<JsonNode, T> converter) {
		if (!persistenceEnabled) {
			return Map.of();
		}
		try (Stream<Path> files = Files.list(directory.toPath())) {
			Map<File, T> result = new HashMap<>();
			files.filter(path -> !Files.isDirectory(path))
					.filter(path -> path.toFile().getName().endsWith(EXTENSION_YML)
					                || path.toFile().getName().endsWith(EXTENSION_YAML))
					.forEach(path -> {
						try {
							T value = converter.apply(mapper.readTree(path.toFile()));
							if (value != null) {
								result.put(path.toFile(), value);
							}
						} catch (IOException | IllegalArgumentException e) {
							log.error(new PipelineParsingException(path.getFileName().toString()).getMessage());
						}
					});
			return result;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static boolean isLink(JsonNode node) {
		return node != null && node.has(TEMPLATE_FIELD) && !node.has(INPUT_FIELD);
	}

	private void persistPipelineToFile(PipelineConfig pipeline, PipelineTemplateLink link) {
		if (exists(pipeline.getName())) {
			throw new PipelineAlreadyExistsException(pipeline.getName());
		}
		var pipelineConfig = fromPipelineConfig(pipeline);
		var savedFile = pipelineFile(pipeline.getName());

		if (savedFile.exists()) {
			AtomicInteger count = new AtomicInteger();
			boolean success = false;
			do {
				savedFile = new File(directory, savedFile.getName().replace(EXTENSION_YML, ("(%d)%s").formatted(count.incrementAndGet(), EXTENSION_YML)));
				if (!savedFile.exists()) {
					success = true;
				}
			} while (!success);
		}

		try {
			// A pipeline created from a template is stored as its link only: it is expanded again at every start
			writer.writeValue(savedFile, link != null ? link : pipelineConfig);
			activePipelines.put(pipeline.getName(), new SavedPipeline(pipelineConfig, savedFile, link));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private String fileName(String pipeline) {
		return "%s%s".formatted(pipeline, EXTENSION_YML);
	}

	private File pipelineFile(String pipeline) {
		return new File(directory, fileName(pipeline));
	}

	private record SavedPipeline(PipelineConfigTO pipelineConfig, File file, PipelineTemplateLink link) {
	}
}
