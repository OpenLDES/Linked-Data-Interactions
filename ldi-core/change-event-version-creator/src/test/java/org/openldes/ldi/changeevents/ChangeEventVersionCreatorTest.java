package org.openldes.ldi.changeevents;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.rdf.model.*;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.vocabulary.DCTerms;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ChangeEventVersionCreatorTest {

	static final String OBJECT = "https://example.org/id/thing/1";
	static final String V1 = "2026-01-01T00:00:00+01:00";
	static final String V2 = "2026-01-02T00:00:00+01:00";
	static final String EX = "https://example.org/ns#";
	static final String GENERIEK = ChangeEventPredicates.GENERIEK;
	static final String PROV = "http://www.w3.org/ns/prov#";
	static final String AS = "https://www.w3.org/ns/activitystreams#";
	static final Property STATUS = ResourceFactory.createProperty(EX + "status");
	static final Property LABEL = ResourceFactory.createProperty(EX + "label");
	static final Property SHAPE = ResourceFactory.createProperty(EX + "shape");
	static final Property GENERATED_AT = ResourceFactory.createProperty(PROV + "generatedAtTime");
	static final Property VERSIE_ID = ResourceFactory.createProperty(GENERIEK + "versieIdentificator");
	static final Property LOKALE_ID = ResourceFactory.createProperty(GENERIEK + "lokaleIdentificator");
	static final Property CE_TIME = ResourceFactory.createProperty("https://w3id.org/cloudevents#time");
	static final Property CE_ID = ResourceFactory.createProperty("https://w3id.org/cloudevents#id");
	static final Property AS_DELETED = ResourceFactory.createProperty(AS + "deleted");
	static final Resource TOMBSTONE = ResourceFactory.createResource(AS + "Tombstone");
	static final Resource CONCEPT_A = ResourceFactory.createResource("https://example.org/concept/a");
	static final Resource CONCEPT_B = ResourceFactory.createResource("https://example.org/concept/b");
	static final String POS_START = "<gml:pos>";
	static final String POS_END = "</gml:pos>";

	InMemoryObjectStateRepository repository;
	ChangeEventVersionCreator creator;
	ListAppender<ILoggingEvent> logs;
	Logger logger;

	@BeforeEach
	void setUp() {
		repository = new InMemoryObjectStateRepository();
		creator = newCreator(repository);
		logger = (Logger) LoggerFactory.getLogger(ChangeEventVersionCreator.class);
		logs = new ListAppender<>();
		logs.start();
		logger.addAppender(logs);
	}

	@AfterEach
	void tearDown() {
		logger.detachAppender(logs);
	}

	static ChangeEventVersionCreator newCreator(ObjectStateRepository repository) {
		return newCreator(repository, false);
	}

	static ChangeEventVersionCreator newCreator(ObjectStateRepository repository, boolean eventIdInVersionIri) {
		return new ChangeEventVersionCreator(ChangeEventPredicates.defaults(),
				Pattern.compile("\\.(create|update|delete|transform)\\.v\\d+$"),
				Pattern.compile("\\.correction\\."), eventIdInVersionIri, repository);
	}

	static Model event(String resource) {
		return RDFParser.source(resource).toModel();
	}

	static Model events(String name) {
		return event("events/" + name + ".ttl");
	}

	static Model withEventId(Model event, String id) {
		Resource node = event.listSubjectsWithProperty(CE_ID).next();
		event.removeAll(node, CE_ID, null);
		node.addProperty(CE_ID, id);
		return event;
	}

	List<ILoggingEvent> warnings() {
		return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
	}

	static Resource version(Model model, String iri) {
		return model.getResource(iri);
	}

	static Set<RDFNode> values(Model model, String iri, Property attribute) {
		return new HashSet<>(model.listObjectsOfProperty(model.getResource(iri), attribute).toList());
	}

	/** The attribute triples of a version: everything except the version metadata. */
	static Set<Property> attributePredicates(Model model, String iri) {
		Set<Property> predicates = new HashSet<>();
		model.listStatements(model.getResource(iri), null, (RDFNode) null)
				.forEachRemaining(s -> predicates.add(s.getPredicate()));
		predicates.removeIf(p -> !p.getURI().startsWith(EX));
		return predicates;
	}

	/** Review Focus 5: one IRI subject, every blank node the object of exactly one triple, typed timestamp. */
	static void assertLdesReady(Model model) {
		Set<Resource> iriSubjects = new HashSet<>();
		model.listSubjects().forEachRemaining(s -> {
			if (s.isURIResource()) iriSubjects.add(s);
		});
		assertThat(iriSubjects).hasSize(1);
		Set<Resource> blanks = new HashSet<>();
		model.listStatements().forEachRemaining(s -> {
			if (s.getSubject().isAnon()) blanks.add(s.getSubject());
			if (s.getObject().isAnon()) blanks.add(s.getObject().asResource());
		});
		for (Resource blank : blanks) {
			assertThat(model.listStatements(null, null, blank).toList()).as("references to %s", blank).hasSize(1);
		}
		List<RDFNode> times = model.listObjectsOfProperty(GENERATED_AT).toList();
		assertThat(times).hasSize(1);
		assertThat(times.getFirst().asLiteral().getDatatypeURI()).isEqualTo(XSDDatatype.XSDdateTime.getURI());
	}

	@Test
	void create_givesOneVersionWithTheEventsAttributes() {
		List<Model> out = creator.transform(events("create"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V1;
		Resource version = version(v, iri);
		assertThat(v.contains(version, DCTerms.isVersionOf, v.getResource(OBJECT))).isTrue();
		assertThat(v.contains(version, GENERATED_AT, v.createTypedLiteral("2026-01-01T00:00:00.1+01:00",
				XSDDatatype.XSDdateTime))).isTrue();
		assertThat(v.contains(version, VERSIE_ID, V1)).isTrue();
		assertThat(v.contains(version, LOKALE_ID, "1")).isTrue();
		assertThat(v.contains(version, CE_ID, "1")).isTrue();
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_A);
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("X", "nl"));
		assertThat(attributePredicates(v, iri)).containsExactlyInAnyOrder(STATUS, LABEL);
		assertThat(v.listStatements(null, RDF.type, (RDFNode) null).toList()).isEmpty();
		assertLdesReady(v);

		ObjectState state = repository.get(OBJECT).orElseThrow();
		assertThat(state.lastEventId()).isEqualTo("1");
		assertThat(state.versionId()).isEqualTo(V1);
		assertThat(state.deleted()).isFalse();
		assertThat(state.attributes().contains(ObjectState.PLACEHOLDER, STATUS, CONCEPT_A)).isTrue();
		assertThat(state.attributes().contains(ObjectState.PLACEHOLDER, LABEL, state.attributes().createLiteral("X", "nl"))).isTrue();
		assertThat(warnings()).isEmpty();
	}

	@Test
	void create_onAKnownObject_replacesTheAttributesWithoutWarning() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("create-again"));

		assertThat(out).hasSize(1);
		String iri = OBJECT + "/" + V2;
		assertThat(values(out.getFirst(), iri, STATUS)).containsExactly(CONCEPT_B);
		assertThat(attributePredicates(out.getFirst(), iri)).containsExactly(STATUS);
		assertThat(warnings()).isEmpty();
	}

	@Test
	void update_replacesOnlyTheNamedAttribute() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("update-status"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V2;
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_B);
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("X", "nl"));
		assertThat(v.contains(version(v, iri), CE_ID, "2")).isTrue();
		assertThat(warnings()).isEmpty();
		assertThat(repository.get(OBJECT).orElseThrow().lastEventId()).isEqualTo("2");
		assertLdesReady(v);
	}

	@Test
	void update_withoutNewValue_clearsTheAttribute() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("update-clear-label"));

		assertThat(out).hasSize(1);
		String iri = OBJECT + "/" + V2;
		assertThat(attributePredicates(out.getFirst(), iri)).containsExactly(STATUS);
		assertThat(repository.get(OBJECT).orElseThrow().attributes().contains(ObjectState.PLACEHOLDER, LABEL)).isFalse();
		assertThat(warnings()).isEmpty();
	}

	@Test
	void update_withAnOldValueMismatch_logsAWarningAndIsApplied() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("update-mismatch"));

		assertThat(out).hasSize(1);
		assertThat(values(out.getFirst(), OBJECT + "/" + V2, STATUS)).containsExactly(CONCEPT_B);
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2", EX + "status");
	}

	@Test
	void update_withoutAttributes_givesANewVersionWithTheSameAttributes() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("update-no-attributes"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V2;
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_A);
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("X", "nl"));
		assertThat(warnings()).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"update-status", "delete"})
	void updateOrDelete_onAnUnknownObject_givesNothingAndAWarning(String name) {
		List<Model> out = creator.transform(events(name));

		assertThat(out).isEmpty();
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2");
		assertThat(repository.get(OBJECT)).isEmpty();
	}

	@Test
	void delete_givesATombstoneAndMarksTheStateDeleted() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(events("delete"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V2;
		Resource version = version(v, iri);
		assertThat(v.contains(version, RDF.type, TOMBSTONE)).isTrue();
		assertThat(v.contains(version, AS_DELETED, v.createTypedLiteral("2026-01-02T00:00:00.2+01:00",
				XSDDatatype.XSDdateTime))).isTrue();
		assertThat(v.contains(version, DCTerms.isVersionOf, v.getResource(OBJECT))).isTrue();
		assertThat(attributePredicates(v, iri)).isEmpty();
		assertLdesReady(v);
		ObjectState state = repository.get(OBJECT).orElseThrow();
		assertThat(state.deleted()).isTrue();
		assertThat(state.lastEventId()).isEqualTo("2");
		assertThat(state.attributes().isEmpty()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"update-after-delete", "delete"})
	void updateOrDelete_onADeletedObject_givesNothingAndAWarning(String name) {
		creator.transform(events("create"));
		creator.transform(events("delete"));
		logs.list.clear();
		Model event = events(name);
		if (name.equals("delete")) withEventId(event, "3");

		List<Model> out = creator.transform(event);

		assertThat(out).isEmpty();
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 3");
		assertThat(repository.get(OBJECT).orElseThrow().lastEventId()).isEqualTo("2");
	}

	@ParameterizedTest
	@ValueSource(strings = {"transform", "correction-transform", "no-payload", "unknown-kind"})
	void transformsEventsWithoutPayloadAndUnknownKinds_giveNothing(String name) {
		creator.transform(events("create"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		List<Model> out = creator.transform(events(name));

		assertThat(out).isEmpty();
		assertThat(warnings()).isEmpty();
		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
	}

	@ParameterizedTest
	@ValueSource(strings = {"1", "2", "0"})
	void replayedEvent_withAnIdNotAboveTheStoredOne_givesNothingAndLeavesTheStateUnchanged(String id) {
		creator.transform(events("create"));
		creator.transform(events("update-status"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		List<Model> out = creator.transform(withEventId(events("update-mismatch"), id));

		assertThat(out).isEmpty();
		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
	}

	@Test
	void replayedEvent_idsAreComparedNumerically() {
		creator.transform(withEventId(events("create"), "9"));

		assertThat(creator.transform(withEventId(events("update-status"), "10"))).hasSize(1);
		assertThat(creator.transform(withEventId(events("update-mismatch"), "10"))).isEmpty();
		assertThat(creator.transform(withEventId(events("update-mismatch"), "009"))).isEmpty();
	}

	@Test
	void nonNumericIds_onlyTheExactStoredIdIsSkipped() {
		creator.transform(withEventId(events("create"), "b"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		assertThat(creator.transform(withEventId(events("update-status"), "b"))).isEmpty();
		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);

		assertThat(creator.transform(withEventId(events("update-status"), "a"))).hasSize(1);
		assertThat(repository.get(OBJECT).orElseThrow().lastEventId()).isEqualTo("a");
	}

	@Test
	void twoEventsWithTheSameVersionId_theSecondVersionUsesTheEventTimeInItsIriAndVersionId() {
		creator.transform(events("create"));
		List<Model> first = creator.transform(events("update-status"));

		List<Model> second = creator.transform(events("update-same-versie"));

		assertThat(first.getFirst().containsResource(ResourceFactory.createResource(OBJECT + "/" + V2))).isTrue();
		assertThat(second).hasSize(1);
		Model v = second.getFirst();
		String iri = OBJECT + "/2026-01-02T00:00:00.5+01:00";
		assertThat(v.contains(version(v, iri), VERSIE_ID, "2026-01-02T00:00:00.5+01:00")).isTrue();
		assertThat(v.contains(version(v, iri), VERSIE_ID, V2)).isFalse();
		assertThat(v.containsResource(ResourceFactory.createResource(OBJECT + "/" + V2))).isFalse();
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("Y", "nl"));
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_B);
		assertThat(repository.get(OBJECT).orElseThrow().versionId()).isEqualTo("2026-01-02T00:00:00.5+01:00");
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, V2);
		assertLdesReady(v);
	}

	@Test
	void withTheEventIdInTheIri_eventsThatShareAVersionIdAndTimeKeepThatVersionId() {
		creator = newCreator(repository, true);
		creator.transform(events("create"));

		for (String id : List.of("2", "3", "a b/c")) {
			Model event = withEventId(events("update-status"), id);
			replace(event, VERSIE_ID, V1);
			event.listSubjectsWithProperty(CE_ID).next().removeAll(CE_TIME)
					.addProperty(CE_TIME, "2026-01-01T00:00:00.1+01:00", XSDDatatype.XSDdateTime);

			Model v = creator.transform(event).getFirst();

			String iri = OBJECT + "/" + V1 + "/" + (id.equals("a b/c") ? "a%20b%2Fc" : id);
			assertThat(v.contains(version(v, iri), VERSIE_ID, V1)).isTrue();
			assertLdesReady(v);
		}
	}

	@Test
	void blankNodeValues_areCopiedWithTheirFullDescription() {
		List<Model> out = creator.transform(events("create-shape"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V1;
		Set<RDFNode> shapes = values(v, iri, SHAPE);
		assertThat(shapes).hasSize(2).allMatch(RDFNode::isAnon);
		Property asGml = v.createProperty("http://www.opengis.net/ont/geosparql#asGML");
		Resource point = v.createResource("http://www.opengis.net/ont/sf#Point");
		Set<String> positions = new HashSet<>();
		for (RDFNode shape : shapes) {
			assertThat(v.contains(shape.asResource(), RDF.type, point)).isTrue();
			Literal gml = v.getProperty(shape.asResource(), asGml).getLiteral();
			assertThat(gml.getDatatypeURI()).isEqualTo("http://www.opengis.net/ont/geosparql#gmlLiteral");
			String lexical = gml.getLexicalForm();
			positions.add(lexical.substring(lexical.indexOf(POS_START) + POS_START.length(), lexical.indexOf(POS_END)));
		}
		assertThat(positions).containsExactlyInAnyOrder("100.0 200.0", "300.0 400.0");
		assertLdesReady(v);
	}

	@Test
	void blankNodeValues_areFreshInEveryVersion() {
		List<Model> first = creator.transform(events("create-shape"));
		List<Model> second = creator.transform(events("update-no-attributes"));

		Model v1 = first.getFirst();
		Model v2 = second.getFirst();
		Set<RDFNode> shapes1 = values(v1, OBJECT + "/" + V1, SHAPE);
		Set<RDFNode> shapes2 = values(v2, OBJECT + "/" + V2, SHAPE);
		assertThat(shapes2).hasSize(2).doesNotContainAnyElementsOf(shapes1);
		assertThat(v2.size()).isEqualTo(v1.size());
		assertLdesReady(v2);
	}

	@Test
	void blankNodeValues_compareByTheirDescription_andAreReplacedWithoutLeftovers() {
		creator.transform(events("create-shape"));

		List<Model> out = creator.transform(events("update-shape"));

		assertThat(warnings()).isEmpty();
		Model v = out.getFirst();
		Set<RDFNode> shapes = values(v, OBJECT + "/" + V2, SHAPE);
		assertThat(shapes).hasSize(1);
		assertThat(v.listObjectsOfProperty(v.createProperty("http://www.opengis.net/ont/geosparql#asGML")).toList())
				.hasSize(1).allMatch(gml -> gml.asLiteral().getLexicalForm().contains("500.0 600.0"));
		Model state = repository.get(OBJECT).orElseThrow().attributes();
		// placeholder: shape + label; the one point: type + asGML
		assertThat(state.size()).isEqualTo(4);
		assertLdesReady(v);
	}

	@ParameterizedTest
	@ValueSource(strings = {"update-shared-blank", "update-cycle-blank"})
	void valueWithASharedOrCyclicBlankNode_isSkippedWithAWarning(String name) {
		creator.transform(events("create"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		List<Model> out = creator.transform(events(name));

		assertThat(out).isEmpty();
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2");
		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
	}

	@Test
	void everyVersion_isReadyForAnLdesServer() {
		for (Model v : List.of(creator.transform(events("create-shape")).getFirst(),
				creator.transform(events("update-status")).getFirst(),
				creator.transform(events("update-same-versie")).getFirst())) {
			assertLdesReady(v);
		}
		assertLdesReady(creator.transform(withEventId(events("delete"), "4")).getFirst());
	}

	@ParameterizedTest
	@ValueSource(strings = {"object", "event", "version"})
	void over_long_values_are_skipped_with_one_warning(String which) {
		Model event = events("create");
		String tooLong = "a".repeat(which.equals("object") ? ChangeEventVersionCreator.MAX_OBJECT_IRI_LENGTH + 1
				: ChangeEventVersionCreator.MAX_ID_LENGTH + 1);
		switch (which) {
			case "object" -> replace(event, LOKALE_ID, tooLong);
			case "event" -> withEventId(event, tooLong);
			default -> replace(event, VERSIE_ID, tooLong);
		}

		assertThat(creator.transform(event)).isEmpty();
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).doesNotContain(tooLong);
		assertThat(repository.get("https://example.org/id/thing/" + (which.equals("object") ? tooLong : "1"))).isEmpty();
	}

	@Test
	void values_at_the_limit_are_applied() {
		Model event = events("create");
		replace(event, VERSIE_ID, "a".repeat(ChangeEventVersionCreator.MAX_ID_LENGTH));

		assertThat(creator.transform(event)).hasSize(1);
	}

	private static void replace(Model event, Property property, String value) {
		Resource node = event.listSubjectsWithProperty(property).next();
		event.removeAll(node, property, null);
		node.addProperty(property, value);
	}

	@Test
	void prepare_leaves_the_repository_unchanged_and_commit_saves() {
		var prepared = creator.prepare(events("create"));

		assertThat(prepared.versions()).hasSize(1);
		assertThat(prepared.newState()).isPresent();
		assertThat(repository.get(OBJECT)).isEmpty();

		creator.commit(prepared);
		assertThat(repository.get(OBJECT).orElseThrow().lastEventId()).isEqualTo("1");
	}

	@Test
	void prepared_event_that_is_not_committed_can_be_prepared_again() {
		creator.prepare(events("create"));

		assertThat(creator.prepare(events("create")).versions()).hasSize(1);
	}

	@Test
	void skipped_event_gives_a_prepared_without_state() {
		var prepared = creator.prepare(events("update-status"));

		assertThat(prepared.versions()).isEmpty();
		assertThat(prepared.newState()).isEmpty();
		creator.commit(prepared);
		assertThat(repository.get(OBJECT)).isEmpty();
	}
}
