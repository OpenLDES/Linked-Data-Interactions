package org.openldes.ldi.changeevents;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.apache.jena.rdf.model.*;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openldes.ldi.changeevents.ChangeEventVersionCreatorTest.*;

class CorrectionEventsTest {

	static final String VC = "2026-01-01T12:00:00+01:00";
	static final Property WAS_REVISION_OF = ResourceFactory.createProperty(PROV + "wasRevisionOf");

	static final Property CORRECTED_EVENT = ResourceFactory.createProperty(ChangeEventPredicates.CHANGEFEEDS + "corrigeertId");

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

	static Model correction(String name) {
		return ChangeEventVersionCreatorTest.event("corrections/" + name + ".ttl");
	}

	List<ILoggingEvent> warnings() {
		return logs.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
	}

	@Test
	void correctionThatOnlyAffectsHistory_isSkippedAndLeavesTheStateUnchanged() {
		creator.transform(events("create"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		assertThat(creator.transform(correction("history-only"))).isEmpty();

		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
		assertThat(warnings()).isEmpty();
	}

	@Test
	void correctionTransform_isSkipped() {
		creator.transform(events("create"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		assertThat(creator.transform(events("correction-transform"))).isEmpty();

		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
	}

	@Test
	void correctionCreate_isAppliedAsACreate() {
		List<Model> out = creator.transform(correction("create"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + V1;
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_A);
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("X", "nl"));
		assertThat(v.listObjectsOfProperty(WAS_REVISION_OF).toList()).isEmpty();
		assertThat(repository.get(OBJECT).orElseThrow().versionId()).isEqualTo(V1);
	}

	@Test
	void correctionWithoutVersionId_usesTheEventTime() {
		List<Model> out = creator.transform(correction("create-without-versie"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String time = "2026-01-01T00:00:00.1+01:00";
		Resource version = v.getResource(OBJECT + "/" + time);
		assertThat(v.contains(version, VERSIE_ID, time)).isTrue();
		assertLdesReady(v);
	}

	@Test
	void gemistEvent_isAppliedAsAnUpdateComparedWithTheOldValue() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(correction("update-gemist"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + VC;
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_B);
		assertThat(values(v, iri, LABEL)).containsExactly(v.createLiteral("X", "nl"));
		assertThat(v.listObjectsOfProperty(WAS_REVISION_OF).toList()).isEmpty();
		// oudeWaarde (concept/z) differs from the state (concept/a); foutieveWaarde is ignored
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2", EX + "status");
		assertLdesReady(v);
	}

	@Test
	void inhoudCorrectie_isAppliedAsAnUpdateComparedWithTheWrongValue_andRevisesTheCorrectedVersion() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(correction("update-inhoud"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		String iri = OBJECT + "/" + VC;
		Resource version = v.getResource(iri);
		assertThat(values(v, iri, STATUS)).containsExactly(CONCEPT_B);
		assertThat(v.contains(version, WAS_REVISION_OF, v.getResource(OBJECT + "/" + V1))).isTrue();
		assertThat(v.contains(version, VERSIE_ID, VC)).isTrue();
		// foutieveWaarde (concept/a) matches the state; oudeWaarde (concept/z) is ignored
		assertThat(warnings()).isEmpty();
		assertLdesReady(v);
	}

	@Test
	void withTheEventIdInTheIri_aContentCorrectionLinksToTheIriOfTheCorrectedVersion() {
		creator = newCreator(repository, true);
		Resource corrected = creator.transform(events("create")).getFirst().listSubjectsWithProperty(VERSIE_ID).next();

		Model v = creator.transform(correction("update-inhoud-same-versie")).getFirst();

		Resource version = v.getResource(OBJECT + "/" + V1 + "/2");
		assertThat(corrected.getURI()).isEqualTo(OBJECT + "/" + V1 + "/1");
		assertThat(v.contains(version, WAS_REVISION_OF, corrected)).isTrue();
		assertThat(v.contains(version, VERSIE_ID, V1)).isTrue();
		assertThat(warnings()).isEmpty();
		assertLdesReady(v);
	}

	@Test
	void withTheEventIdInTheIri_aCorrectionThatDoesNotNameTheEvent_hasNoLink() {
		creator = newCreator(repository, true);
		creator.transform(events("create"));
		Model event = correction("update-inhoud");
		event.removeAll(null, CORRECTED_EVENT, null);

		Model v = creator.transform(event).getFirst();

		assertThat(values(v, OBJECT + "/" + VC + "/2", STATUS)).containsExactly(CONCEPT_B);
		assertThat(v.listObjectsOfProperty(WAS_REVISION_OF).toList()).isEmpty();
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2");
	}

	@Test
	void inhoudCorrectie_withoutWrongValue_expectsAnEmptyValue() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(correction("update-inhoud-without-foutieve"));

		assertThat(out).hasSize(1);
		assertThat(values(out.getFirst(), OBJECT + "/" + VC, STATUS)).containsExactly(CONCEPT_B);
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2", EX + "status");
	}

	@Test
	void inhoudCorrectie_reusingTheCorrectedVersionId_usesTheEventTimeInTheIriAndVersionId() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(correction("update-inhoud-same-versie"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		Resource version = v.getResource(OBJECT + "/2026-01-02T00:00:00.2+01:00");
		assertThat(v.contains(version, VERSIE_ID, "2026-01-02T00:00:00.2+01:00")).isTrue();
		assertThat(v.contains(version, VERSIE_ID, V1)).isFalse();
		assertThat(repository.get(OBJECT).orElseThrow().versionId()).isEqualTo("2026-01-02T00:00:00.2+01:00");
		assertThat(v.contains(version, WAS_REVISION_OF, v.getResource(OBJECT + "/" + V1))).isTrue();
		assertThat(v.containsResource(ResourceFactory.createResource(OBJECT + "/" + V1))).isTrue();
		assertThat(v.listSubjects().filterKeep(Resource::isURIResource).toList()).containsExactly(version);
		assertThat(warnings()).isEmpty();
		assertLdesReady(v);
	}

	@Test
	void correctionDelete_isAppliedAsADelete() {
		creator.transform(events("create"));

		List<Model> out = creator.transform(correction("delete"));

		assertThat(out).hasSize(1);
		Model v = out.getFirst();
		assertThat(v.contains(v.getResource(OBJECT + "/" + V2), RDF.type, TOMBSTONE)).isTrue();
		assertThat(repository.get(OBJECT).orElseThrow().deleted()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"missing-category", "unknown-category"})
	void correctionWithAMissingOrUnknownCategory_isSkippedWithAWarning(String name) {
		creator.transform(events("create"));
		ObjectState before = repository.get(OBJECT).orElseThrow();

		assertThat(creator.transform(correction(name))).isEmpty();

		assertThat(repository.get(OBJECT).orElseThrow()).isSameAs(before);
		assertThat(warnings()).hasSize(1);
		assertThat(warnings().getFirst().getFormattedMessage()).contains(OBJECT, "event 2");
	}
}
