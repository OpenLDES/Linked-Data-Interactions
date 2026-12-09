package org.openldes.ldio.pipeline.web;

import org.openldes.ldio.pipeline.web.dto.LinkedPipelineTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.openldes.ldio.pipeline.web.dto.TemplatePipelinesTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

@Tag(name = "Pipeline controller")
public interface OpenApiPipelineController {
    String APPLICATION_YAML_VALUE = "application/yaml";

    @ApiResponse(responseCode = "200", description = "A list of all active pipelines is shown. Pipelines created from a template are shown expanded, with their template and parameters. With view=by-template, they are grouped under their template instead.", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(oneOf = {PipelineTO.class, TemplatePipelinesTO.class})),
            @Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(oneOf = {PipelineTO.class, TemplatePipelinesTO.class}))
    })
    @ApiResponse(responseCode = "400", description = "Unknown view.", content = @Content(schema = @Schema(hidden = true)))
    @Operation(summary = "Get a list of all active pipelines.")
    @GetMapping
    ResponseEntity<List<?>> overview(@Parameter(description = "Optional. \"by-template\" groups pipelines created from a template under their template.") String view);

    @ApiResponse(responseCode = "200", description = "The pipeline. For a pipeline created from a template: the template definition with the parameter values of this pipeline.", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(oneOf = {PipelineTO.class, LinkedPipelineTO.class})),
            @Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(oneOf = {PipelineTO.class, LinkedPipelineTO.class}))
    })
    @ApiResponse(responseCode = "404", description = "No pipeline with this name exists.", content = @Content(mediaType = MediaType.TEXT_PLAIN_VALUE, schema = @Schema(type = "string", description = "The error message.")))
    @Operation(summary = "Get one pipeline.")
    Object getPipeline(@PathVariable String pipeline);

    @ApiResponse(responseCode = "201", description = "The new pipeline is returned.", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineTO.class)),
            @Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineTO.class))
    })
    @Operation(summary = "Create a new pipeline. Declared parameters are resolved with their defaults.")
    @PostMapping
    PipelineTO addPipeline(@RequestBody(description = "The pipeline configuration", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = PipelineConfigTO.class)),
            @Content(mediaType = APPLICATION_YAML_VALUE, schema = @Schema(implementation = PipelineConfigTO.class))
    }) PipelineConfigTO config);

    @ApiResponse(responseCode = "202")
    @ApiResponse(responseCode = "204")
    @Operation(summary = "Delete a pipeline.")
    ResponseEntity<Void> deletePipeline(@PathVariable String pipeline);

}
