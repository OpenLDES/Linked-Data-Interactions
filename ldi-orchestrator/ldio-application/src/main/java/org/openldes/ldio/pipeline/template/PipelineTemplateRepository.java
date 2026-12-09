package org.openldes.ldio.pipeline.template;

import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;

import java.util.List;
import java.util.Optional;

public interface PipelineTemplateRepository {
	/**
	 * @return all stored templates, sorted by name
	 */
	List<PipelineTemplateTO> getAll();

	Optional<PipelineTemplateTO> get(String template);

	boolean exists(String template);

	/**
	 * Stores a template. Does not check whether it already exists.
	 */
	void save(PipelineTemplateTO template);

	/**
	 * Deletes a template. Does not check whether pipelines are linked to it.
	 *
	 * @return <code>true</code> if the template existed and was deleted
	 */
	boolean delete(String template);
}
