package org.openldes.ldio.pipeline.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.openldes.ldio.pipeline.web.dto.PipelineParametersTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

import static org.openldes.ldio.pipeline.web.OpenApiPipelineController.APPLICATION_YAML_VALUE;

@Tag(name = "Pipeline template controller")
public interface OpenApiPipelineTemplateController {
	String ERROR_MESSAGE = "The error message.";

	@ApiResponse(responseCode = "200", description = "All stored templates, with their parameters.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class)),
			@Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class))
	})
	@Operation(summary = "Get a list of all pipeline templates.")
	List<PipelineTemplateTO> getTemplates();

	@ApiResponse(responseCode = "201", description = "The template is validated and stored. No pipeline is started.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class)),
			@Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class))
	})
	@ApiResponse(responseCode = "400", description = "The template is invalid.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@ApiResponse(responseCode = "409", description = "A template with this name already exists.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@Operation(summary = "Store a pipeline template.")
	PipelineTemplateTO storeTemplate(@RequestBody(description = "The template: its name and a pipeline definition with parameters", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class)),
			@Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineTemplateTO.class))
	}) PipelineTemplateTO template);

	@ApiResponse(responseCode = "201", description = "The new pipeline, expanded.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineTO.class)),
			@Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineTO.class))
	})
	@ApiResponse(responseCode = "400", description = "Missing, unknown or invalid parameter values, or the pipeline could not be initialised.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@ApiResponse(responseCode = "404", description = "No template with this name exists.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@ApiResponse(responseCode = "409", description = "A pipeline with the resulting name already exists.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@Operation(summary = "Create a pipeline from a template.",
			description = "The body holds only the parameter values, keyed by parameter name. Components can't be overridden.")
	PipelineTO createPipeline(@PathVariable String template, @RequestBody(description = "The parameter values", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineParametersTO.class),
					examples = @ExampleObject(name = "customer", value = "{\"key\": \"value\"}")),
			@Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineParametersTO.class),
					examples = @ExampleObject(name = "customer", value = "key: value\n"))
	}) PipelineParametersTO parameters);

	@ApiResponse(responseCode = "204", description = "The template is deleted.")
	@ApiResponse(responseCode = "404", description = "No template with this name exists.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@ApiResponse(responseCode = "409", description = "Pipelines are still linked to the template. The response lists them.",
			content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = ERROR_MESSAGE)))
	@Operation(summary = "Delete a pipeline template.")
	ResponseEntity<Void> deleteTemplate(@PathVariable String template);
}
