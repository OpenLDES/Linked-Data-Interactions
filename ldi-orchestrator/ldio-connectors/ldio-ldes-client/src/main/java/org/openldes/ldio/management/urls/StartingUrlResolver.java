package org.openldes.ldio.management.urls;

import ldes.client.treenodesupplier.StartingTreeNodeSupplier;
import org.apache.jena.riot.Lang;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;

import java.time.Duration;
import java.util.concurrent.*;
import java.util.function.UnaryOperator;

/**
 * Liveness check that runs before a url is added to a running LDES Client: it resolves the url to its starting
 * TreeNode, the same way the client resolves its configured urls at start-up.
 * <p>
 * The check runs on the calling thread's behalf and never touches the state of the crawl. The whole check, redirects
 * included, must finish within the timeout. The RequestExecutor must not retry: a caller waits for the answer.
 */
public class StartingUrlResolver {

	private static final ExecutorService CHECK_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

	private final UnaryOperator<String> resolution;
	private final Duration timeout;

	public StartingUrlResolver(RequestExecutor requestExecutor, Lang lang, Duration timeout) {
		this(url -> new StartingTreeNodeSupplier(requestExecutor).getStart(url, lang).getStartingNodeUrl(), timeout);
	}

	StartingUrlResolver(UnaryOperator<String> resolution, Duration timeout) {
		this.resolution = resolution;
		this.timeout = timeout;
	}

	/**
	 * @param url the url to resolve
	 * @return the url of the starting TreeNode
	 * @throws UnresolvableUrlException when the url cannot be resolved within the timeout
	 */
	public String resolve(String url) {
		final Future<String> check = CHECK_EXECUTOR.submit(() -> resolution.apply(url));
		try {
			return check.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			check.cancel(true);
			throw new UnresolvableUrlException(url, "no answer within %s".formatted(timeout));
		} catch (ExecutionException e) {
			final Throwable cause = e.getCause() != null ? e.getCause() : e;
			throw new UnresolvableUrlException(url, cause.getMessage());
		} catch (InterruptedException e) {
			check.cancel(true);
			Thread.currentThread().interrupt();
			throw new UnresolvableUrlException(url, "the check was interrupted");
		}
	}
}
