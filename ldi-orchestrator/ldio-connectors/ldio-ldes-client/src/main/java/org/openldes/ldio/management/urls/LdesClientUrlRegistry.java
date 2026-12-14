package org.openldes.ldio.management.urls;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Metrics;
import org.openldes.ldio.pipeline.creation.events.PipelineDeletedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.openldes.ldio.pipeline.PipelineConfig.PIPELINE_NAME;

/**
 * Keeps the starting urls of every running LDES Client pipeline with <code>dynamic-urls</code> enabled
 */
@Component
public class LdesClientUrlRegistry {
	static final String URLS_ACTIVE_METRIC = "ldio_ldes_client_urls_active";

	private final Map<String, LdesClientUrls> urlsByPipeline = new ConcurrentHashMap<>();

	public void register(String pipelineName, LdesClientUrls ldesClientUrls) {
		urlsByPipeline.put(pipelineName, ldesClientUrls);
		// registering a gauge twice returns the existing one, which always looks up the current client of the pipeline
		Gauge.builder(URLS_ACTIVE_METRIC, this, registry -> registry.countActiveUrls(pipelineName))
				.tag(PIPELINE_NAME, pipelineName)
				.register(Metrics.globalRegistry);
	}

	public void unregister(String pipelineName) {
		urlsByPipeline.remove(pipelineName);
	}

	public Optional<LdesClientUrls> get(String pipelineName) {
		return Optional.ofNullable(urlsByPipeline.get(pipelineName));
	}

	@EventListener
	public void pipelineDeletedEventHandler(PipelineDeletedEvent event) {
		unregister(event.pipelineId());
	}

	private double countActiveUrls(String pipelineName) {
		return get(pipelineName).map(LdesClientUrls::countActiveUrls).orElse(0L);
	}
}
