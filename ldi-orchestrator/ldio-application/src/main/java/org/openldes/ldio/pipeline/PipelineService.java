package org.openldes.ldio.pipeline;

import org.openldes.ldio.pipeline.exception.PipelineException;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;

import java.io.File;

public interface PipelineService {
	/**
	 * Adds a pipeline to the application
	 *
	 * @param pipeline configuration of a pipeline to add
	 * @return the pipeline configuration
	 * @throws PipelineException when something goes wrong while creating or adding the pipeline
	 */
	default PipelineConfig addPipeline(PipelineConfig pipeline) throws PipelineException {
		return addPipeline(pipeline, (PipelineTemplateLink) null);
	}

	/**
	 * Adds a pipeline, created from a template, to the application
	 *
	 * @param pipeline expanded configuration of a pipeline to add
	 * @param link     the template link to persist, <code>null</code> for a plain pipeline
	 * @return the pipeline configuration
	 * @throws PipelineException when something goes wrong while creating or adding the pipeline
	 */
	PipelineConfig addPipeline(PipelineConfig pipeline, PipelineTemplateLink link) throws PipelineException;

	/**
	 * Adds a pipeline to the application and persists the config to a file
	 *
	 * @param pipeline      configuration of a pipeline to add
	 * @param persistedFile file whereto the pipeline configuration must be persisted
	 * @return the pipeline configuration
	 * @throws PipelineException when something goes wrong while creating or adding the pipeline
	 */
	default PipelineConfig addPipeline(PipelineConfig pipeline, File persistedFile) throws PipelineException {
		return addPipeline(pipeline, persistedFile, null);
	}

	/**
	 * Adds an already persisted pipeline to the application
	 *
	 * @param pipeline      expanded configuration of a pipeline to add
	 * @param persistedFile file the pipeline was read from
	 * @param link          the template link of the pipeline, <code>null</code> for a plain pipeline
	 * @return the pipeline configuration
	 * @throws PipelineException when something goes wrong while creating or adding the pipeline
	 */
	PipelineConfig addPipeline(PipelineConfig pipeline, File persistedFile, PipelineTemplateLink link) throws PipelineException;

	/**
	 * Deletes a pipeline when it exists
	 *
	 * @param pipeline name of the pipeline to be deleted
	 * @return <code>true</code> if deletion succeeded, otherwise <code>false</code>
	 */
	boolean requestDeletion(String pipeline);
}
