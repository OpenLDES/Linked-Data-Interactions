package org.openldes.ldio.pipeline.web;

import org.openldes.ldio.pipeline.PipelineServiceImpl;
import org.openldes.ldio.pipeline.status.PipelineStatusService;
import org.openldes.ldio.pipeline.template.PipelineParameterResolver;
import org.openldes.ldio.pipeline.template.PipelineTemplateService;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path = "/admin/api/v1/pipeline")
public class PipelineController implements OpenApiPipelineController {
	public static final String VIEW_BY_TEMPLATE = "by-template";
	private final PipelineServiceImpl pipelineService;
	private final PipelineStatusService pipelineStatusService;
	private final PipelineTemplateService pipelineTemplateService;
	private final PipelineParameterResolver parameterResolver;

	public PipelineController(PipelineServiceImpl pipelineService, PipelineStatusService pipelineStatusService,
	                          PipelineTemplateService pipelineTemplateService, PipelineParameterResolver parameterResolver) {
		this.pipelineService = pipelineService;
		this.pipelineStatusService = pipelineStatusService;
		this.pipelineTemplateService = pipelineTemplateService;
		this.parameterResolver = parameterResolver;
	}

	/**
	 * Provides an overview of all available running pipelines.
	 *
	 * @param view <code>by-template</code> to group pipelines created from a template under their template;
	 *             omitted for a flat list
	 * @return A list of pipeline objects that containing the configuration and its current state.
	 */
	@Override
	@GetMapping(produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public ResponseEntity<List<?>> overview(@RequestParam(required = false) String view) {
		if (view == null) {
			return ResponseEntity.ok(pipelineService.getPipelines());
		}
		if (VIEW_BY_TEMPLATE.equals(view)) {
			return ResponseEntity.ok(pipelineTemplateService.getPipelinesByTemplate());
		}
		return ResponseEntity.badRequest().build();
	}

	/**
	 * Gets one pipeline. For a pipeline created from a template: the template definition with this pipeline's
	 * parameter values.
	 *
	 * @param pipeline The name of the pipeline
	 * @return the pipeline
	 */
	@Override
	@GetMapping(path = "/{pipeline}", produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public Object getPipeline(@PathVariable String pipeline) {
		return pipelineTemplateService.getPipeline(pipeline);
	}

	/**
	 * Creates a pipeline given its configuration. Parameters declared in the configuration are resolved with their
	 * defaults.
	 *
	 * @param config The configuration to create a pipeline.
	 * @return A pipeline object that containing the configuration and its current state.
	 */
	@Override
	@ResponseStatus(code = HttpStatus.CREATED)
	@PostMapping(consumes = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE}, produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public PipelineTO addPipeline(@RequestBody PipelineConfigTO config) {
		var resolved = parameterResolver.resolve(config, Map.of());
		var pipelineConfig = PipelineConfigTO.fromPipelineConfig(pipelineService.addPipeline(resolved.toPipelineConfig()));

		return PipelineTO.build(pipelineConfig, pipelineStatusService.getPipelineStatus(pipelineConfig.name()), pipelineStatusService.getPipelineStatusChangeSource(pipelineConfig.name()));
	}

	/**
	 * Deletes a pipeline given its name.
	 *
	 * @param pipeline The name of the pipeline to be deleted.
	 * @return A ResponseEntity indicating the result of the deletion operation.
	 *         Returns ResponseEntity.ok() if the pipeline was found and successfully deleted,
	 *         ResponseEntity.noContent() if the pipeline was not found or could not be deleted.
	 */
	@Override
	@DeleteMapping("/{pipeline}")
	public ResponseEntity<Void> deletePipeline(@PathVariable String pipeline) {
		if (pipelineService.requestDeletion(pipeline)) {
			return ResponseEntity.accepted().build();
		} else return ResponseEntity.noContent().build();
	}

}
