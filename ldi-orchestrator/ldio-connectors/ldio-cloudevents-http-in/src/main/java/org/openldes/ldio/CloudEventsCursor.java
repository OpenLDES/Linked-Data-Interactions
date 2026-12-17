package org.openldes.ldio;

/**
 * Position in a paged CloudEvents feed.
 *
 * @param page       the page to fetch next
 * @param eventsDone how many events of that page were already emitted
 * @param etag       the ETag of the last response for that page, or null
 */
public record CloudEventsCursor(long page, int eventsDone, String etag) {
}
