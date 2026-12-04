package org.openldes.ldio.pipeline.exception;

public class PipelineTemplateDoesNotExistException extends PipelineException {
	private final String template;

	public PipelineTemplateDoesNotExistException(String template) {
		this.template = template;
	}

	@Override
	public String getMessage() {
		return "Pipeline template \"%s\": No template like that exists".formatted(template);
	}
}
