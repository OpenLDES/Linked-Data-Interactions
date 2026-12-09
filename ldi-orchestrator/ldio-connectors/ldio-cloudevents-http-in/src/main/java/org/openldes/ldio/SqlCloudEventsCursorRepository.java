package org.openldes.ldio;

import org.openldes.ldi.entities.CloudEventsCursorEntity;

import javax.persistence.EntityManager;
import java.util.Optional;

public class SqlCloudEventsCursorRepository implements CloudEventsCursorRepository {
	private final EntityManager entityManager;

	public SqlCloudEventsCursorRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	@Override
	public Optional<CloudEventsCursor> get(String pipeline) {
		try {
			return Optional.ofNullable(entityManager.find(CloudEventsCursorEntity.class, pipeline))
					.map(entity -> new CloudEventsCursor(entity.getPage(), entity.getEventsDone(), entity.getEtag()));
		} finally {
			// keep the persistence context empty, so no managed entity is kept or dirty checked between calls
			entityManager.clear();
		}
	}

	@Override
	public void save(String pipeline, CloudEventsCursor cursor) {
		final var transaction = entityManager.getTransaction();
		transaction.begin();
		try {
			var merged = entityManager.merge(new CloudEventsCursorEntity(pipeline, cursor.page(), cursor.eventsDone(),
					cursor.etag()));
			transaction.commit();
			// the managed copy is not kept: see get
			entityManager.detach(merged);
		} catch (RuntimeException e) {
			if (transaction.isActive()) {
				transaction.rollback();
			}
			throw e;
		} finally {
			entityManager.clear();
		}
	}

	@Override
	public void close() {
		entityManager.close();
	}
}
