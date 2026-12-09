package org.openldes.ldio.pipeline.persistence;

import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;

import java.io.File;
import java.util.List;
import java.util.Optional;

public interface PipelineRepository {
	/**
	 * Retrieves a list of active pipelines.
	 *
	 * @return A list of PipelineConfigTO objects representing the active pipelines.
	 */
	List<PipelineConfigTO> getActivePipelines();

	/**
	 * Retrieves one active pipeline, expanded.
	 *
	 * @param pipelineName the name of the pipeline
	 * @return the pipeline config, or empty if no such pipeline is active
	 */
	Optional<PipelineConfigTO> getActivePipeline(String pipelineName);

	/**
	 * Store the pipeline config in a file and add to the active pipelines.
	 *
	 * @param pipeline The pipeline config to be saved.
	 */
	default void activateNewPipeline(PipelineConfig pipeline) {
		activateNewPipeline(pipeline, null);
	}

	/**
	 * Store the pipeline in a file and add to the active pipelines. For a pipeline created from a template, only the
	 * link to the template is stored.
	 *
	 * @param pipeline The (expanded) pipeline config.
	 * @param link     The template link of the pipeline, <code>null</code> for a plain pipeline.
	 */
	void activateNewPipeline(PipelineConfig pipeline, PipelineTemplateLink link);

	/**
	 * Adds to the already saved pipeline to the active pipelines.
	 *
	 * @param pipeline The pipeline config to be saved.
	 */
	default void activateExistingPipeline(PipelineConfig pipeline, File persistedFile) {
		activateExistingPipeline(pipeline, persistedFile, null);
	}

	/**
	 * Adds to the already saved pipeline to the active pipelines.
	 *
	 * @param pipeline      The (expanded) pipeline config.
	 * @param persistedFile The file the pipeline was read from.
	 * @param link          The template link of the pipeline, <code>null</code> for a plain pipeline.
	 */
	void activateExistingPipeline(PipelineConfig pipeline, File persistedFile, PipelineTemplateLink link);

	/**
	 * @param pipelineName the name of the pipeline
	 * @return the template link of an active pipeline, or empty for a plain or unknown pipeline
	 */
	Optional<PipelineTemplateLink> getTemplateLink(String pipelineName);

	/**
	 * @param template the name of a template
	 * @return the names of the active pipelines created from that template, sorted
	 */
	List<String> getPipelinesLinkedTo(String template);

	/**
	 * Deletes a pipeline given its name.
	 *
	 * @param pipelineName The name of the pipeline to be deleted.
	 * @return A boolean indicating whether the deletion was successful.
	 * Returns true if the pipeline was found and successfully deleted,
	 * false if the pipeline was not found or could not be deleted due to an IOException.
	 */
	boolean delete(String pipelineName);

	/**
	 * Checks if a pipeline exists.
	 *
	 * @param pipeline The name of the pipeline to check.
	 * @return A boolean indicating whether the pipeline exists.
	 */
	boolean exists(String pipeline);
}
