package org.openldes.ldio.pipeline.exception;

public class InvalidPipelineTemplateException extends PipelineException {
	private final String template;
	private final String reason;

	public InvalidPipelineTemplateException(String template, String reason) {
		this.template = template;
		this.reason = reason;
	}

	@Override
	public String getMessage() {
		return "Invalid pipeline template \"%s\": %s".formatted(template, reason);
	}
}
