package org.openldes.ldio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldi.HibernateUtil;
import org.openldes.ldi.sqlite.SqliteProperties;

import javax.persistence.EntityManager;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class SqlCloudEventsCursorRepositoryTest {

	@TempDir
	Path tempDir;

	@Test
	void when_NothingSaved_then_Empty() {
		final var repository = repository(false);

		assertThat(repository.get("pipeline")).isEmpty();
		repository.close();
	}

	@Test
	void when_Saved_then_ReturnedAndOverwritten() {
		final var repository = repository(false);

		repository.save("pipeline", new CloudEventsCursor(2, 1, "\"etag2\""));
		assertThat(repository.get("pipeline")).contains(new CloudEventsCursor(2, 1, "\"etag2\""));

		repository.save("pipeline", new CloudEventsCursor(3, 0, null));
		assertThat(repository.get("pipeline")).contains(new CloudEventsCursor(3, 0, null));
		assertThat(repository.get("other-pipeline")).isEmpty();
		repository.close();
	}

	@Test
	void when_KeepStateAndReopened_then_CursorStillThere() {
		final var first = repository(true);
		first.save("pipeline", new CloudEventsCursor(7, 42, "W/\"abc\""));
		first.close();

		final var second = repository(true);

		assertThat(second.get("pipeline")).contains(new CloudEventsCursor(7, 42, "W/\"abc\""));
		second.close();
	}

	@Test
	void when_SavedAndRead_then_NoEntityStaysManaged() {
		final var entityManager = entityManager(false);
		final var repository = new SqlCloudEventsCursorRepository(entityManager);
		final var session = entityManager.unwrap(org.hibernate.Session.class);

		repository.save("pipeline", new CloudEventsCursor(2, 1, null));
		assertThat(session.getStatistics().getEntityCount()).isZero();

		assertThat(repository.get("pipeline")).isPresent();
		assertThat(session.getStatistics().getEntityCount()).isZero();
		repository.close();
	}

	private SqlCloudEventsCursorRepository repository(boolean keepState) {
		return new SqlCloudEventsCursorRepository(entityManager(keepState));
	}

	private EntityManager entityManager(boolean keepState) {
		// SqliteProperties prefixes the directory with "./"
		final String directory = Path.of("").toAbsolutePath().relativize(tempDir).toString();
		final var properties = new SqliteProperties(directory, "pipeline", keepState);
		return HibernateUtil.createEntityManagerFromProperties(properties.getProperties());
	}
}
