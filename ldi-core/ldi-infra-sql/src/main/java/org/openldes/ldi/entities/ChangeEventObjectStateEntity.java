package org.openldes.ldi.entities;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import java.io.Serializable;
import java.util.Objects;

/**
 * The state of one object as kept by a change event version creator, per pipeline: the id of the last event applied,
 * the last version id, whether the object is deleted and its attributes as N-Triples.
 */
@Entity
@Table(name = "change_event_object_state")
@IdClass(ChangeEventObjectStateEntity.Key.class)
public class ChangeEventObjectStateEntity {
	@Id
	@Column(name = "pipeline")
	private String pipeline;
	// the lengths are enforced by ChangeEventVersionCreator.MAX_OBJECT_IRI_LENGTH and MAX_ID_LENGTH, which skips
	// events with longer values
	@Id
	@Column(name = "object_iri", length = 1024)
	private String objectIri;
	@Column(name = "last_event_id", length = 255)
	private String lastEventId;
	@Column(name = "version_id", length = 255)
	private String versionId;
	@Column(name = "deleted", nullable = false)
	private boolean deleted;
	@Column(name = "state", columnDefinition = "TEXT")
	private String state;

	public ChangeEventObjectStateEntity() {
	}

	public ChangeEventObjectStateEntity(String pipeline, String objectIri, String lastEventId, String versionId,
	                                    boolean deleted, String state) {
		this.pipeline = pipeline;
		this.objectIri = objectIri;
		this.lastEventId = lastEventId;
		this.versionId = versionId;
		this.deleted = deleted;
		this.state = state;
	}

	public String getPipeline() {
		return pipeline;
	}

	public String getObjectIri() {
		return objectIri;
	}

	public String getLastEventId() {
		return lastEventId;
	}

	public String getVersionId() {
		return versionId;
	}

	public boolean isDeleted() {
		return deleted;
	}

	public String getState() {
		return state;
	}

	public static class Key implements Serializable {
		private String pipeline;
		private String objectIri;

		public Key() {
		}

		public Key(String pipeline, String objectIri) {
			this.pipeline = pipeline;
			this.objectIri = objectIri;
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Key key && Objects.equals(pipeline, key.pipeline) && Objects.equals(objectIri, key.objectIri);
		}

		@Override
		public int hashCode() {
			return Objects.hash(pipeline, objectIri);
		}
	}
}
