package org.openldes.ldio.pipeline.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.openldes.ldio.pipeline.status.PipelineStatus;
import org.openldes.ldio.pipeline.status.StatusChangeSource;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A running pipeline, expanded.
 *
 * @param template   the template this pipeline was created from, <code>null</code> for a plain pipeline
 * @param parameters the parameter values given when the pipeline was created from its template,
 *                   <code>null</code> for a plain pipeline
 */
public record PipelineTO(
		String name,
		PipelineStatus status,
		StatusChangeSource updateSource,
		String description,
		@JsonInclude(JsonInclude.Include.NON_NULL) String template,
		@JsonInclude(JsonInclude.Include.NON_NULL) Map<String, String> parameters,
		InputComponentDefinitionTO input,
		List<ComponentDefinitionTO> transformers,
		List<ComponentDefinitionTO> outputs
) {
	/**
	 * Build a pipeline data transfer object based on the provided information
	 *
	 * @param config             transfer object of the pipeline configuration
	 * @param status             the current status of the pipeline
	 * @param statusChangeSource the source where the pipeline has last been updated
	 * @return a data transfer object of the pipeline
	 */
	public static PipelineTO build(PipelineConfigTO config, PipelineStatus status, StatusChangeSource statusChangeSource) {
		return build(config, status, statusChangeSource, null);
	}

	/**
	 * Build a pipeline data transfer object based on the provided information
	 *
	 * @param config             transfer object of the (expanded) pipeline configuration
	 * @param status             the current status of the pipeline
	 * @param statusChangeSource the source where the pipeline has last been updated
	 * @param link               the template link of the pipeline, <code>null</code> for a plain pipeline
	 * @return a data transfer object of the pipeline
	 */
	public static PipelineTO build(PipelineConfigTO config, PipelineStatus status, StatusChangeSource statusChangeSource,
	                               PipelineTemplateLink link) {
		var input = new InputComponentDefinitionTO(config.input().getName(),
				config.input().getAdapter().map(adapter -> new ComponentDefinitionTO(adapter.name(), adapter.config())).orElse(null),
				config.input().getConfig());
		List<ComponentDefinitionTO> transformers = Optional.ofNullable(config.transformers())
				.orElse(Collections.emptyList())
				.stream()
				.map(componentDefinition -> new ComponentDefinitionTO(componentDefinition.name(), componentDefinition.config()))
				.toList();
		var outputs = config.outputs().stream()
				.map(componentDefinition -> new ComponentDefinitionTO(componentDefinition.name(), componentDefinition.config()))
				.toList();
		return new PipelineTO(config.name(), status, statusChangeSource, config.description(),
				link == null ? null : link.template(), link == null ? null : link.parameters(),
				input, transformers, outputs);
	}
}
