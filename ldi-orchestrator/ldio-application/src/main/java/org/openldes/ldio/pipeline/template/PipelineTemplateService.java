package org.openldes.ldio.pipeline.template;

import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.PipelineServiceImpl;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.openldes.ldio.pipeline.exception.InvalidPipelineTemplateException;
import org.openldes.ldio.pipeline.exception.PipelineDoesNotExistException;
import org.openldes.ldio.pipeline.exception.PipelineTemplateAlreadyExistsException;
import org.openldes.ldio.pipeline.exception.PipelineTemplateDoesNotExistException;
import org.openldes.ldio.pipeline.exception.PipelineTemplateInUseException;
import org.openldes.ldio.pipeline.persistence.PipelineRepository;
import org.openldes.ldio.pipeline.web.dto.ComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.LinkedPipelineTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;
import org.openldes.ldio.pipeline.web.dto.TemplatePipelinesTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;
import java.util.stream.Stream;

import static org.openldes.ldio.pipeline.PipelineConfig.NAME_PATTERN;

/**
 * Manages pipeline templates and the pipelines created from them.
 */
@Service
public class PipelineTemplateService {
	private static final Logger log = LoggerFactory.getLogger(PipelineTemplateService.class);
	private final PipelineTemplateRepository templateRepository;
	private final PipelineRepository pipelineRepository;
	private final PipelineServiceImpl pipelineService;
	private final PipelineParameterResolver resolver;
	private final ApplicationContext applicationContext;

	public PipelineTemplateService(PipelineTemplateRepository templateRepository, PipelineRepository pipelineRepository,
	                               PipelineServiceImpl pipelineService, PipelineParameterResolver resolver,
	                               ApplicationContext applicationContext) {
		this.templateRepository = templateRepository;
		this.pipelineRepository = pipelineRepository;
		this.pipelineService = pipelineService;
		this.resolver = resolver;
		this.applicationContext = applicationContext;
	}

	public List<PipelineTemplateTO> getTemplates() {
		return templateRepository.getAll();
	}

	/**
	 * Validates and stores a template. No pipeline is started.
	 *
	 * @throws InvalidPipelineTemplateException       when the name or definition is missing or invalid
	 * @throws PipelineTemplateAlreadyExistsException when a template with that name exists
	 * @throws InvalidComponentException              when a component does not exist
	 */
	public PipelineTemplateTO storeTemplate(PipelineTemplateTO template) {
		if (template == null || template.template() == null || !template.template().matches(NAME_PATTERN)) {
			throw new InvalidPipelineTemplateException(template == null ? null : template.template(),
					"template name is required and must fulfill regex %s".formatted(NAME_PATTERN));
		}
		if (template.pipeline() == null) {
			throw new InvalidPipelineTemplateException(template.template(), "\"pipeline\" is required");
		}
		if (templateRepository.exists(template.template())) {
			throw new PipelineTemplateAlreadyExistsException(template.template());
		}
		List<String> warnings = resolver.validateDefinition(template.pipeline());
		validateComponents(template.template(), template.pipeline());
		warnings.forEach(log::warn);

		templateRepository.save(template);
		log.atInfo().log("Pipeline template '{}' stored", normalise(template.template()));
		return template;
	}

	/**
	 * Deletes a template, only when no pipelines are linked to it.
	 *
	 * @throws PipelineTemplateDoesNotExistException when the template doesn't exist
	 * @throws PipelineTemplateInUseException        when pipelines are linked to it
	 */
	public void deleteTemplate(String template) {
		if (!templateRepository.exists(template)) {
			throw new PipelineTemplateDoesNotExistException(template);
		}
		List<String> linked = pipelineRepository.getPipelinesLinkedTo(template);
		if (!linked.isEmpty()) {
			throw new PipelineTemplateInUseException(template, linked);
		}
		templateRepository.delete(template);
		log.atInfo().log("Pipeline template '{}' deleted", normalise(template));
	}

	/**
	 * Creates a pipeline from a template.
	 *
	 * @param template   the name of the template
	 * @param parameters the parameter values
	 * @return the expanded pipeline
	 * @throws PipelineTemplateDoesNotExistException when the template doesn't exist
	 */
	public PipelineConfig createPipeline(String template, Map<String, String> parameters) {
		var link = new PipelineTemplateLink(template, parameters);
		return pipelineService.addPipeline(expand(link), link);
	}

	/**
	 * Creates a pipeline that was stored as a link to its template, e.g. at startup.
	 *
	 * @param link          the stored link
	 * @param persistedFile the file the link was read from
	 * @return the expanded pipeline
	 */
	public PipelineConfig createLinkedPipeline(PipelineTemplateLink link, File persistedFile) {
		PipelineConfig pipeline = expand(link);
		log.atInfo().log("Pipeline '{}' expanded from template '{}' ({})",
				normalise(pipeline.getName()), normalise(link.template()), persistedFile.getName());
		return pipelineService.addPipeline(pipeline, persistedFile, link);
	}

	/**
	 * @return linked pipelines grouped under their template ({@link TemplatePipelinesTO}), and plain pipelines as
	 * {@link PipelineTO}
	 */
	public List<Object> getPipelinesByTemplate() {
		Map<String, List<TemplatePipelinesTO.Instance>> instancesPerTemplate = new LinkedHashMap<>();
		List<PipelineTO> plain = new ArrayList<>();
		pipelineService.getPipelines().stream()
				.sorted(Comparator.comparing(PipelineTO::name))
				.forEach(pipeline -> {
					if (pipeline.template() == null) {
						plain.add(pipeline);
					} else {
						instancesPerTemplate.computeIfAbsent(pipeline.template(), t -> new ArrayList<>())
								.add(new TemplatePipelinesTO.Instance(pipeline.name(), pipeline.status(),
										pipeline.updateSource(), pipeline.parameters()));
					}
				});
		Stream<Object> groups = instancesPerTemplate.entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.map(entry -> new TemplatePipelinesTO(entry.getKey(),
						templateRepository.get(entry.getKey()).map(PipelineTemplateTO::pipeline).orElse(null),
						entry.getValue()));
		return Stream.concat(groups, plain.stream()).toList();
	}

	/**
	 * @return for a linked pipeline a {@link LinkedPipelineTO}, otherwise a {@link PipelineTO}
	 * @throws PipelineDoesNotExistException when the pipeline doesn't exist
	 */
	public Object getPipeline(String pipelineName) {
		PipelineTO pipeline = pipelineService.getPipeline(pipelineName)
				.orElseThrow(() -> new PipelineDoesNotExistException(pipelineName));
		if (pipeline.template() == null) {
			return pipeline;
		}
		PipelineConfigTO definition = templateRepository.get(pipeline.template())
				.map(PipelineTemplateTO::pipeline)
				.orElse(null);
		return new LinkedPipelineTO(pipeline.name(), pipeline.status(), pipeline.updateSource(),
				pipeline.template(), pipeline.parameters(), definition);
	}

	private PipelineConfig expand(PipelineTemplateLink link) {
		PipelineTemplateTO template = templateRepository.get(link.template())
				.orElseThrow(() -> new PipelineTemplateDoesNotExistException(link.template()));
		return resolver.resolve(template.pipeline(), link.parameters()).toPipelineConfig();
	}

	private void validateComponents(String template, PipelineConfigTO definition) {
		if (definition.input() == null || definition.outputs() == null || definition.outputs().isEmpty()) {
			throw new InvalidPipelineTemplateException(template, "an input and at least one output are required");
		}
		Stream.of(
						Stream.of(definition.input().getName()),
						definition.input().getAdapter().map(ComponentDefinitionTO::name).stream(),
						definition.transformers().stream().map(ComponentDefinitionTO::name),
						definition.outputs().stream().map(ComponentDefinitionTO::name))
				.flatMap(s -> s)
				.filter(name -> name == null || !applicationContext.containsBean(name))
				.findFirst()
				.ifPresent(name -> {
					throw new InvalidComponentException(template, Objects.toString(name));
				});
	}

	private static String normalise(String input) {
		return input == null ? null : input.replaceAll("[\n\r]", "_");
	}
}
