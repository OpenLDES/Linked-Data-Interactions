package org.openldes.ldio.pipeline.exception;

import java.util.List;

/**
 * Thrown when the parameters of a pipeline or pipeline template are invalid: an undeclared placeholder, a missing
 * required value, an unknown value, ... All problems found are reported at once.
 */
public class PipelineParameterException extends PipelineException {
	private final String pipeline;
	private final List<String> problems;

	public PipelineParameterException(String pipeline, List<String> problems) {
		this.pipeline = pipeline;
		this.problems = List.copyOf(problems);
	}

	public List<String> getProblems() {
		return problems;
	}

	@Override
	public String getMessage() {
		return "Invalid parameters for \"%s\": %s".formatted(pipeline, String.join("; ", problems));
	}
}
