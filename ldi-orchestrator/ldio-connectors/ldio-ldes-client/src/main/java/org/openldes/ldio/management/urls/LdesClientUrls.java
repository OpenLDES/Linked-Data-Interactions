package org.openldes.ldio.management.urls;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import ldes.client.treenodesupplier.TreeNodeProcessor;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;

import java.util.Comparator;
import java.util.List;

import static org.openldes.ldio.pipeline.PipelineConfig.PIPELINE_NAME;

/**
 * The starting urls of one running LDES Client pipeline, which can be listed, added and removed.
 * <p>
 * Changes are queued on the {@link TreeNodeProcessor} and applied on its crawl thread. The listing is a snapshot that
 * the crawl thread keeps up to date, so this class never touches the state of the crawl itself.
 */
public class LdesClientUrls {
	static final String URLS_ADDED_METRIC = "ldio_ldes_client_urls_added";
	static final String URLS_REMOVED_METRIC = "ldio_ldes_client_urls_removed";
	static final String URLS_REJECTED_METRIC = "ldio_ldes_client_urls_rejected";

	private final TreeNodeProcessor treeNodeProcessor;
	private final StartingUrlResolver startingUrlResolver;
	private final Counter added;
	private final Counter removed;
	private final Counter rejected;

	public LdesClientUrls(String pipelineName, TreeNodeProcessor treeNodeProcessor, StartingUrlResolver startingUrlResolver) {
		this.treeNodeProcessor = treeNodeProcessor;
		this.startingUrlResolver = startingUrlResolver;
		this.added = Metrics.counter(URLS_ADDED_METRIC, PIPELINE_NAME, pipelineName);
		this.removed = Metrics.counter(URLS_REMOVED_METRIC, PIPELINE_NAME, pipelineName);
		this.rejected = Metrics.counter(URLS_REJECTED_METRIC, PIPELINE_NAME, pipelineName);
	}

	/**
	 * @return the starting urls with the status of their own TreeNode, sorted by url
	 */
	public List<LdesClientUrlTo> getUrls() {
		return treeNodeProcessor.getStartingUrls().entrySet().stream()
				.map(entry -> new LdesClientUrlTo(entry.getKey(), entry.getValue().name()))
				.sorted(Comparator.comparing(LdesClientUrlTo::url))
				.toList();
	}

	/**
	 * Resolves the url, then queues it to be added
	 *
	 * @param url the url to add
	 * @return the result, with the resolved url
	 * @throws UnresolvableUrlException when the url does not resolve to a TreeNode
	 */
	public AddUrlResult addUrl(String url) {
		final String resolvedUrl;
		try {
			resolvedUrl = startingUrlResolver.resolve(url);
		} catch (UnresolvableUrlException e) {
			rejected.increment();
			throw e;
		}
		final TreeNodeStatus status = treeNodeProcessor.getStartingUrls().get(resolvedUrl);
		if (status != null && status != TreeNodeStatus.REMOVED) {
			return new AddUrlResult(new LdesClientUrlTo(resolvedUrl, status.name()), true);
		}
		treeNodeProcessor.addUrl(resolvedUrl);
		added.increment();
		return new AddUrlResult(new LdesClientUrlTo(resolvedUrl, LdesClientUrlTo.PENDING), false);
	}

	/**
	 * Queues the url to be removed
	 *
	 * @param url a starting url, as listed by {@link #getUrls()}
	 * @return the result
	 */
	public RemoveUrlResult removeUrl(String url) {
		final TreeNodeStatus status = treeNodeProcessor.getStartingUrls().get(url);
		if (status == null) {
			return RemoveUrlResult.NOT_FOUND;
		}
		if (status == TreeNodeStatus.REMOVED) {
			return RemoveUrlResult.ALREADY_REMOVED;
		}
		treeNodeProcessor.removeUrl(url);
		removed.increment();
		return RemoveUrlResult.QUEUED;
	}

	/**
	 * @return the number of starting urls that are not removed
	 */
	long countActiveUrls() {
		return treeNodeProcessor.getStartingUrls().values().stream()
				.filter(status -> status != TreeNodeStatus.REMOVED)
				.count();
	}

	/**
	 * @param url            the resolved url, with its current status, or {@link LdesClientUrlTo#PENDING}
	 * @param alreadyPresent <code>true</code> if the url was already an active starting url, so nothing was queued
	 */
	public record AddUrlResult(LdesClientUrlTo url, boolean alreadyPresent) {
	}

	public enum RemoveUrlResult {
		QUEUED, ALREADY_REMOVED, NOT_FOUND
	}
}
