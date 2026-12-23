package org.openldes.ldi.changeevents;

/**
 * The IRIs a {@link ChangeEventVersionCreator} reads from a change event. All are configurable;
 * {@link #defaults()} gives the CloudEvents, generiek and changefeeds IRIs.
 *
 * @param eventType           the event type (envelope)
 * @param eventId             the event id (envelope)
 * @param eventTime           the event time (envelope)
 * @param objectId            the local id of the changed object (payload)
 * @param objectNamespace     the namespace of the changed object (payload)
 * @param versionId           the version id of the changed object (payload)
 * @param attributes          the list of changed attributes (payload)
 * @param oldValue            the value of an attribute before the change
 * @param newValue            the value of an attribute after the change
 * @param affectsCurrentState whether a correction affects the current state
 * @param correctionCategory  the category of a correction
 * @param corrects            the node describing what a correction corrects
 * @param correctedVersion    the version id of the corrected version, on the {@link #corrects} node
 * @param correctedEvent      the event id of the corrected event, on the {@link #corrects} node
 * @param wrongValue          the wrong value an attribute had, for a content correction
 */
public record ChangeEventPredicates(
		String eventType,
		String eventId,
		String eventTime,
		String objectId,
		String objectNamespace,
		String versionId,
		String attributes,
		String oldValue,
		String newValue,
		String affectsCurrentState,
		String correctionCategory,
		String corrects,
		String correctedVersion,
		String correctedEvent,
		String wrongValue) {

	public static final String CLOUDEVENTS = "https://w3id.org/cloudevents#";
	public static final String GENERIEK = "https://data.vlaanderen.be/ns/generiek#";
	public static final String CHANGEFEEDS = "https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#";

	public static ChangeEventPredicates defaults() {
		return new ChangeEventPredicates(
				CLOUDEVENTS + "type",
				CLOUDEVENTS + "id",
				CLOUDEVENTS + "time",
				GENERIEK + "lokaleIdentificator",
				GENERIEK + "naamruimte",
				GENERIEK + "versieIdentificator",
				CHANGEFEEDS + "attribuut",
				CHANGEFEEDS + "oudeWaarde",
				CHANGEFEEDS + "nieuweWaarde",
				CHANGEFEEDS + "invloedOpHuidigeToestand",
				CHANGEFEEDS + "correctieCategorie",
				CHANGEFEEDS + "correctie",
				CHANGEFEEDS + "corrigeertTijdstip",
				CHANGEFEEDS + "corrigeertId",
				CHANGEFEEDS + "foutieveWaarde");
	}
}
