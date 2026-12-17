package org.openldes.ldi.changeevents;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.Lang;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldi.HibernateUtil;
import org.openldes.ldi.sqlite.SqliteProperties;

import javax.persistence.EntityManager;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class SqlObjectStateRepositoryTest {

	private static final String OBJECT = "https://example.org/id/thing/1";

	@TempDir
	Path tempDir;

	private static Model attributes() {
		Model model = ModelFactory.createDefaultModel();
		RDFParser.fromString("""
				<urn:ldi:change-event-state> <https://example.org/ns/label> "X"@nl ;
				    <https://example.org/ns/status> <https://example.org/concept/a> ;
				    <https://example.org/ns/position> _:p .
				_:p a <https://example.org/ns/Point> ;
				    <https://example.org/ns/wkt> "POINT (1 2)" .
				""", Lang.TURTLE).parse(model);
		return model;
	}

	private EntityManager entityManager(boolean keepState) {
		// SqliteProperties prefixes the directory with "./"
		String directory = Path.of("").toAbsolutePath().relativize(tempDir).toString();
		var properties = new SqliteProperties(directory, "shared", keepState);
		return HibernateUtil.createEntityManagerFromProperties(properties.getProperties());
	}

	private SqlObjectStateRepository repository(String pipeline, boolean keepState) {
		return new SqlObjectStateRepository(entityManager(keepState), pipeline);
	}

	@Test
	void does_not_keep_entities_managed_after_save_and_get() {
		var entityManager = entityManager(false);
		var repository = new SqlObjectStateRepository(entityManager, "p1");
		var session = entityManager.unwrap(org.hibernate.Session.class);

		repository.save(new ObjectState(OBJECT, "5", "v1", false, attributes()));
		assertThat(session.getStatistics().getEntityCount()).isZero();

		repository.get(OBJECT).orElseThrow();
		assertThat(session.getStatistics().getEntityCount()).isZero();
		repository.close();
	}

	@Test
	void nothing_saved_gives_empty() {
		var repository = repository("p1", false);
		assertThat(repository.get(OBJECT)).isEmpty();
		repository.close();
	}

	@Test
	void save_and_get_round_trip_and_overwrite() {
		var repository = repository("p1", false);
		repository.save(new ObjectState(OBJECT, "5", "v1", false, attributes()));

		var state = repository.get(OBJECT).orElseThrow();
		assertThat(state.objectIri()).isEqualTo(OBJECT);
		assertThat(state.lastEventId()).isEqualTo("5");
		assertThat(state.versionId()).isEqualTo("v1");
		assertThat(state.deleted()).isFalse();
		assertThat(state.attributes().isIsomorphicWith(attributes())).isTrue();

		repository.save(new ObjectState(OBJECT, "6", "v2", true, ModelFactory.createDefaultModel()));
		var deleted = repository.get(OBJECT).orElseThrow();
		assertThat(deleted.lastEventId()).isEqualTo("6");
		assertThat(deleted.deleted()).isTrue();
		assertThat(deleted.attributes().isEmpty()).isTrue();
		repository.close();
	}

	@Test
	void two_pipelines_with_the_same_object_do_not_see_each_other() {
		var first = repository("p1", true);
		first.save(new ObjectState(OBJECT, "5", "v1", false, attributes()));
		first.close();

		var other = repository("p2", true);
		assertThat(other.get(OBJECT)).isEmpty();
		other.save(new ObjectState(OBJECT, "9", "v9", false, ModelFactory.createDefaultModel()));
		other.close();

		var again = repository("p1", true);
		assertThat(again.get(OBJECT).orElseThrow().lastEventId()).isEqualTo("5");
		again.close();
	}
}
