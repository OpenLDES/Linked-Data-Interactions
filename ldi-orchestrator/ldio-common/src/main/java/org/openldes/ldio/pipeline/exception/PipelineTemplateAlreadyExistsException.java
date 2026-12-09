package org.openldes.ldio.pipeline.exception;

public class PipelineTemplateAlreadyExistsException extends PipelineException {
	private final String template;

	public PipelineTemplateAlreadyExistsException(String template) {
		this.template = template;
	}

	@Override
	public String getMessage() {
		return "Cannot store pipeline template \"%s\". A template with this name already exists.".formatted(template);
	}
}
