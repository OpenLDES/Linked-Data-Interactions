package org.openldes.ldi.entities;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/**
 * Where a paged CloudEvents feed input stopped: per pipeline, the page, how many events of that page were emitted
 * and the ETag of the last response for that page.
 */
@Entity
@Table(name = "cloudevents_cursor")
public class CloudEventsCursorEntity {
	@Id
	private String pipeline;
	@Column(name = "page", nullable = false)
	private long page;
	@Column(name = "events_done", nullable = false)
	private int eventsDone;
	@Column(name = "etag")
	private String etag;

	public CloudEventsCursorEntity() {
	}

	public CloudEventsCursorEntity(String pipeline, long page, int eventsDone, String etag) {
		this.pipeline = pipeline;
		this.page = page;
		this.eventsDone = eventsDone;
		this.etag = etag;
	}

	public String getPipeline() {
		return pipeline;
	}

	public long getPage() {
		return page;
	}

	public int getEventsDone() {
		return eventsDone;
	}

	public String getEtag() {
		return etag;
	}
}
