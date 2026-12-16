package org.openldes.ldio.pipeline.exception;

import java.util.List;

/**
 * The configuration of a pipeline does not match the {@code @LdioConnector} declarations of its components.
 * Carries all errors found, not only the first one.
 */
public class PipelineValidationException extends PipelineException {
	private final String pipeline;
	private final List<String> errors;

	public PipelineValidationException(String pipeline, List<String> errors) {
		this.pipeline = pipeline;
		this.errors = List.copyOf(errors);
	}

	public List<String> getErrors() {
		return errors;
	}

	@Override
	public String getMessage() {
		return "Pipeline \"%s\": invalid configuration:\n - %s".formatted(pipeline, String.join("\n - ", errors));
	}
}
