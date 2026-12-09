package org.openldes.ldio.pipeline.web.dto;

import org.openldes.ldio.pipeline.status.PipelineStatus;
import org.openldes.ldio.pipeline.status.StatusChangeSource;

import java.util.List;
import java.util.Map;

/**
 * The pipelines linked to one template, as returned by <code>GET /admin/api/v1/pipeline?view=by-template</code>
 *
 * @param template  the name of the template
 * @param pipeline  the template definition, unexpanded
 * @param instances the pipelines created from the template
 */
public record TemplatePipelinesTO(String template, PipelineConfigTO pipeline, List<Instance> instances) {

	public record Instance(String name, PipelineStatus status, StatusChangeSource updateSource,
	                       Map<String, String> parameters) {
	}
}
