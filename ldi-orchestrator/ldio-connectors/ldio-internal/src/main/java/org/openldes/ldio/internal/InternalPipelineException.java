package org.openldes.ldio.internal;

/**
 * Thrown when a model can't be handed from one pipeline to another. It travels back to the source pipeline, exactly
 * like an exception in any other output.
 */
public class InternalPipelineException extends RuntimeException {
	public InternalPipelineException(String message) {
		super(message);
	}

	public static InternalPipelineException loop(String source, String target) {
		return new InternalPipelineException(
				"Pipeline '%s' can't deliver to '%s': '%s' can deliver back to '%s', which would create a loop"
						.formatted(source, target, target, source));
	}

	public static InternalPipelineException unavailable(String target) {
		return new InternalPipelineException("Pipeline '%s' is not available for internal delivery".formatted(target));
	}

	public static InternalPipelineException interrupted(String target) {
		return new InternalPipelineException("Interrupted while waiting for halted pipeline '%s' to resume".formatted(target));
	}
}
