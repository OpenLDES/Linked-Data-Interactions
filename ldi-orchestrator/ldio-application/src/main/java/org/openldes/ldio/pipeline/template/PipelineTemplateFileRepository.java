package org.openldes.ldio.pipeline.template;

import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.openldes.ldio.pipeline.OrchestratorConfig;
import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.stream.Stream;

import static org.openldes.ldio.pipeline.persistence.PipelineFileRepository.EXTENSION_YAML;
import static org.openldes.ldio.pipeline.persistence.PipelineFileRepository.EXTENSION_YML;

/**
 * Stores templates in <code>&lt;orchestrator.directory&gt;/templates/&lt;template&gt;.yml</code>, or in memory when no
 * directory is configured. Templates on disk are loaded when the repository is created, so before any pipeline is
 * initialised.
 */
@Service
public class PipelineTemplateFileRepository implements PipelineTemplateRepository {
	public static final String TEMPLATES_DIRECTORY = "templates";
	private final Logger log = LoggerFactory.getLogger(PipelineTemplateFileRepository.class);
	private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
	private final ObjectWriter writer = mapper.writer(new DefaultPrettyPrinter());
	private final Map<String, StoredTemplate> templates = new ConcurrentSkipListMap<>();
	private final File directory;

	public PipelineTemplateFileRepository(OrchestratorConfig config) {
		if (config.getDirectory() != null) {
			directory = new File(config.getDirectory(), TEMPLATES_DIRECTORY);
			directory.mkdirs();
			loadTemplates();
		} else {
			directory = null;
		}
	}

	@Override
	public List<PipelineTemplateTO> getAll() {
		return templates.values().stream().map(StoredTemplate::template).toList();
	}

	@Override
	public Optional<PipelineTemplateTO> get(String template) {
		return Optional.ofNullable(templates.get(template)).map(StoredTemplate::template);
	}

	@Override
	public boolean exists(String template) {
		return templates.containsKey(template);
	}

	@Override
	public void save(PipelineTemplateTO template) {
		File file = null;
		if (directory != null) {
			file = new File(directory, template.template() + EXTENSION_YML);
			try {
				writer.writeValue(file, template);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		templates.put(template.template(), new StoredTemplate(template, file));
	}

	@Override
	public boolean delete(String template) {
		StoredTemplate stored = templates.remove(template);
		if (stored == null) {
			return false;
		}
		if (stored.file() != null) {
			try {
				Files.deleteIfExists(stored.file().toPath());
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return true;
	}

	private void loadTemplates() {
		try (Stream<Path> files = Files.list(directory.toPath())) {
			files.filter(path -> !Files.isDirectory(path))
					.filter(path -> path.getFileName().toString().endsWith(EXTENSION_YML)
					                || path.getFileName().toString().endsWith(EXTENSION_YAML))
					.forEach(this::loadTemplate);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void loadTemplate(Path path) {
		try {
			PipelineTemplateTO template = mapper.readValue(path.toFile(), PipelineTemplateTO.class);
			if (template.template() == null || template.pipeline() == null) {
				log.error("Template file \"{}\": \"template\" and \"pipeline\" are required", path.getFileName());
				return;
			}
			if (templates.containsKey(template.template())) {
				log.error("Template file \"{}\": template \"{}\" already loaded from another file, skipped",
						path.getFileName(), template.template());
				return;
			}
			templates.put(template.template(), new StoredTemplate(template, path.toFile()));
			log.info("Loaded pipeline template \"{}\" from \"{}\"", template.template(), path.getFileName());
		} catch (IOException e) {
			log.error("Template file \"{}\": could not be parsed: {}", path.getFileName(), e.getMessage());
		}
	}

	private record StoredTemplate(PipelineTemplateTO template, File file) {
	}
}
