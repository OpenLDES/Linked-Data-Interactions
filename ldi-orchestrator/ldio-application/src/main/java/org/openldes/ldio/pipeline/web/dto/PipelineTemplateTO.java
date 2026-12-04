package org.openldes.ldio.pipeline.web.dto;

/**
 * A pipeline template: a pipeline definition with parameters, stored under its own name.
 *
 * @param template the name of the template
 * @param pipeline the pipeline definition, with <code>{{...}}</code> placeholders
 */
public record PipelineTemplateTO(String template, PipelineConfigTO pipeline) {
}
