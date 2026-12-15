package org.openldes.ldio.management.urls;

public class UnresolvableUrlException extends RuntimeException {
	public UnresolvableUrlException(String url, String reason) {
		super("Url %s could not be resolved to a TreeNode: %s".formatted(url, reason));
	}
}
