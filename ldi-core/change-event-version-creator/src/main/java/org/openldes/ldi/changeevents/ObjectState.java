package org.openldes.ldi.changeevents;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;

/**
 * The current state of one object, as kept by a {@link ChangeEventVersionCreator}.
 *
 * @param objectIri   the IRI of the object
 * @param lastEventId the id of the last event applied to this object
 * @param versionId   the version id of the last version (the event's own version id, also when the version IRI
 *                    had to use the event time)
 * @param deleted     whether the object is deleted
 * @param attributes  the current attributes: triples <code>&lt;urn:ldi:change-event-state&gt; &lt;attribute class&gt;
 *                    value</code>, plus the descriptions of blank-node values; empty for a deleted object
 */
public record ObjectState(String objectIri, String lastEventId, String versionId, boolean deleted, Model attributes) {

	public static final String PLACEHOLDER_IRI = "urn:ldi:change-event-state";
	public static final Resource PLACEHOLDER = ResourceFactory.createResource(PLACEHOLDER_IRI);
}
