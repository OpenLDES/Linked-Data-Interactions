package org.openldes.ldio.pipeline;

import org.openldes.ldio.pipeline.creation.PipelineCreatorService;
import org.openldes.ldio.pipeline.creation.events.PipelineShutdownEvent;
import org.openldes.ldio.pipeline.exception.PipelineAlreadyExistsException;
import org.openldes.ldio.pipeline.exception.PipelineException;
import org.openldes.ldio.pipeline.exception.PipelineInitialisationException;
import org.openldes.ldio.pipeline.persistence.PipelineRepository;
import org.openldes.ldio.pipeline.status.PipelineStatusService;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;
import java.util.Optional;

@Service
public class PipelineServiceImpl implements PipelineService {
	private static final Logger log = LoggerFactory.getLogger(PipelineServiceImpl.class);
	private final PipelineCreatorService pipelineCreatorService;
	private final PipelineStatusService pipelineStatusService;
	private final PipelineRepository pipelineRepository;

	public PipelineServiceImpl(PipelineCreatorService pipelineCreatorService, PipelineStatusService pipelineStatusService,
	                           PipelineRepository pipelineRepository) {
		this.pipelineCreatorService = pipelineCreatorService;
		this.pipelineStatusService = pipelineStatusService;
		this.pipelineRepository = pipelineRepository;
	}

	@EventListener
	public void handlePipelineShutdown(PipelineShutdownEvent event) {
		this.requestDeletion(event.pipelineId());
	}

	@Override
	public PipelineConfig addPipeline(PipelineConfig pipeline, PipelineTemplateLink link) throws PipelineException {
		if (pipelineRepository.exists(pipeline.getName())) {
			throw new PipelineAlreadyExistsException(pipeline.getName());
		} else {
			try {
				pipelineCreatorService.initialisePipeline(pipeline);
				pipelineRepository.activateNewPipeline(pipeline, link);
				log.atInfo().log("CREATION of pipeline '{}' successfully finished", formatPipelineName(pipeline.getName()));
				return pipeline;
			} catch (RuntimeException e) {
				throw new PipelineInitialisationException(pipeline.getName(), e);
			}
		}
	}

	@Override
	public PipelineConfig addPipeline(PipelineConfig pipeline, File persistedFile, PipelineTemplateLink link) throws PipelineException {
		if (pipelineRepository.exists(pipeline.getName())) {
			throw new PipelineAlreadyExistsException(pipeline.getName());
		} else {
			try {
				pipelineCreatorService.initialisePipeline(pipeline);
				pipelineRepository.activateExistingPipeline(pipeline, persistedFile, link);
				log.atInfo().log("CREATION of pipeline '{}' successfully finished", formatPipelineName(pipeline.getName()));
				return pipeline;
			} catch (RuntimeException e) {
				throw new PipelineInitialisationException(pipeline.getName(), e);
			}
		}
	}

	public List<PipelineTO> getPipelines() {
		return pipelineRepository.getActivePipelines()
				.stream()
				.map(this::toPipelineTO)
				.toList();
	}

	/**
	 * @param pipelineName the name of the pipeline
	 * @return the active pipeline, expanded, or empty when it doesn't exist
	 */
	public Optional<PipelineTO> getPipeline(String pipelineName) {
		return pipelineRepository.getActivePipeline(pipelineName).map(this::toPipelineTO);
	}

	public PipelineTO toPipelineTO(PipelineConfigTO config) {
		return PipelineTO.build(config,
				pipelineStatusService.getPipelineStatus(config.name()),
				pipelineStatusService.getPipelineStatusChangeSource(config.name()),
				pipelineRepository.getTemplateLink(config.name()).orElse(null));
	}

	@Override
	public boolean requestDeletion(String pipelineName) {
		if (pipelineRepository.exists(pipelineName)) {
			pipelineStatusService.stopPipeline(pipelineName);
			deletePipelineFromServices(pipelineName);
			log.atInfo().log("DELETION of pipeline '{}' successfully finished", formatPipelineName(pipelineName));
			return true;
		} else {
			return false;
		}
	}

	private void deletePipelineFromServices(String pipeline) {
		pipelineRepository.delete(pipeline);
		pipelineCreatorService.removePipeline(pipeline);
	}

	private String formatPipelineName(String pipelineName) {
		return pipelineName.replaceAll("[\n\r]", "_");
	}
}
