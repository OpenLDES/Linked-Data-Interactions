package org.openldes.ldio.pipeline.web;

import org.openldes.ldio.pipeline.PipelineServiceImpl;
import org.openldes.ldio.pipeline.exception.PipelineAlreadyExistsException;
import org.openldes.ldio.pipeline.template.PipelineTemplateService;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineParametersTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static org.openldes.ldio.pipeline.web.OpenApiPipelineController.APPLICATION_YAML_VALUE;

@RestController
@RequestMapping(path = "/admin/api/v1/pipeline-template")
public class PipelineTemplateController implements OpenApiPipelineTemplateController {
	private final PipelineTemplateService templateService;
	private final PipelineServiceImpl pipelineService;

	public PipelineTemplateController(PipelineTemplateService templateService, PipelineServiceImpl pipelineService) {
		this.templateService = templateService;
		this.pipelineService = pipelineService;
	}

	@Override
	@GetMapping(produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public List<PipelineTemplateTO> getTemplates() {
		return templateService.getTemplates();
	}

	@Override
	@ResponseStatus(code = HttpStatus.CREATED)
	@PostMapping(consumes = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE}, produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public PipelineTemplateTO storeTemplate(@RequestBody PipelineTemplateTO template) {
		return templateService.storeTemplate(template);
	}

	@Override
	@ResponseStatus(code = HttpStatus.CREATED)
	@PostMapping(path = "/{template}", consumes = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE}, produces = {MediaType.APPLICATION_JSON_VALUE, APPLICATION_YAML_VALUE})
	public PipelineTO createPipeline(@PathVariable String template, @RequestBody(required = false) PipelineParametersTO parameters) {
		var pipeline = templateService.createPipeline(template, parameters == null ? Map.of() : parameters.getValues());
		return pipelineService.toPipelineTO(PipelineConfigTO.fromPipelineConfig(pipeline));
	}

	@Override
	@DeleteMapping("/{template}")
	public ResponseEntity<Void> deleteTemplate(@PathVariable String template) {
		templateService.deleteTemplate(template);
		return ResponseEntity.noContent().build();
	}

	/**
	 * On this endpoint, an existing pipeline name is a conflict (409), unlike <code>POST /pipeline</code> (400).
	 */
	@ExceptionHandler(PipelineAlreadyExistsException.class)
	public ResponseEntity<String> handlePipelineAlreadyExists(PipelineAlreadyExistsException ex) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
	}
}
