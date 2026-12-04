package org.openldes.ldio.pipeline.web.dto;

import org.openldes.ldio.pipeline.status.PipelineStatus;
import org.openldes.ldio.pipeline.status.StatusChangeSource;

import java.util.Map;

/**
 * A pipeline created from a template, as returned by <code>GET /admin/api/v1/pipeline/{pipeline}</code>
 *
 * @param template   the name of the template
 * @param parameters the parameter values given when the pipeline was created
 * @param pipeline   the template definition, unexpanded
 */
public record LinkedPipelineTO(String name, PipelineStatus status, StatusChangeSource updateSource,
                               String template, Map<String, String> parameters, PipelineConfigTO pipeline) {
}
