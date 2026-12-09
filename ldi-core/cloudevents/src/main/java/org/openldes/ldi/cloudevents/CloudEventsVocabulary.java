package org.openldes.ldi.cloudevents;

/**
 * IRIs of the CloudEvents RDF vocabulary.
 */
public final class CloudEventsVocabulary {

	public static final String CE = "https://w3id.org/cloudevents#";
	public static final String DATA = CE + "data";
	public static final String DATASCHEMA = CE + "dataschema";
	public static final String TYPE = CE + "type";
	public static final String ID = CE + "id";
	public static final String TIME = CE + "time";

	private CloudEventsVocabulary() {
	}
}
