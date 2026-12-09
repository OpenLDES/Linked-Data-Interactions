package org.openldes.ldio.pipeline.template;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What is stored for a pipeline created from a template: the template name and the parameter values given when the
 * pipeline was created. The pipeline itself is expanded from the template every time it is created.
 *
 * @param template   the name of the template
 * @param parameters the parameter values, as given in the create request (defaults are not included)
 */
public record PipelineTemplateLink(String template, Map<String, String> parameters) {
	public PipelineTemplateLink(String template, Map<String, String> parameters) {
		this.template = template;
		this.parameters = parameters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parameters);
	}
}
