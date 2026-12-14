package org.openldes.ldio.management.urls;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param url    a starting url of the LDES Client
 * @param status the status of the TreeNode of the url, or PENDING when the change is queued but not applied yet
 */
public record LdesClientUrlTo(
		String url,
		@Schema(example = "MUTABLE_AND_ACTIVE", description = "NOT_VISITED, MUTABLE_AND_ACTIVE, IMMUTABLE_WITH_UNPROCESSED_MEMBERS, IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS, REMOVED or PENDING")
		String status) {
	public static final String PENDING = "PENDING";
}
