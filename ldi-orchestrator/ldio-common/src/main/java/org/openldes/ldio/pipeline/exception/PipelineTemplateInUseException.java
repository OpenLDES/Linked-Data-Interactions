package org.openldes.ldio.pipeline.exception;

import java.util.List;

public class PipelineTemplateInUseException extends PipelineException {
	private final String template;
	private final List<String> pipelines;

	public PipelineTemplateInUseException(String template, List<String> pipelines) {
		this.template = template;
		this.pipelines = List.copyOf(pipelines);
	}

	public List<String> getPipelines() {
		return pipelines;
	}

	@Override
	public String getMessage() {
		return "Cannot delete pipeline template \"%s\". Pipelines still linked to it: %s"
				.formatted(template, String.join(", ", pipelines));
	}
}
