package org.openldes.ldio.config;

import org.openldes.ldi.HibernateUtil;
import org.openldes.ldi.postgres.PostgresProperties;
import org.openldes.ldi.sqlite.SqliteProperties;
import org.openldes.ldi.valueobjects.StatePersistenceStrategy;
import org.openldes.ldio.CloudEventsCursorRepository;
import org.openldes.ldio.InMemoryCloudEventsCursorRepository;
import org.openldes.ldio.SqlCloudEventsCursorRepository;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.persistence.PersistenceProperties;

public class CloudEventsCursorRepositoryFactory {
	public static final StatePersistenceStrategy DEFAULT_PERSISTENCE_STRATEGY = StatePersistenceStrategy.MEMORY;
	public static final boolean DEFAULT_KEEP_STATE = false;

	private CloudEventsCursorRepositoryFactory() {
	}

	public static CloudEventsCursorRepository getRepository(ComponentProperties properties) {
		final StatePersistenceStrategy persistenceStrategy = properties.getOptionalProperty(PersistenceProperties.STATE)
				.flatMap(StatePersistenceStrategy::from)
				.orElse(DEFAULT_PERSISTENCE_STRATEGY);

		return switch (persistenceStrategy) {
			case POSTGRES -> new SqlCloudEventsCursorRepository(
					HibernateUtil.createEntityManagerFromProperties(createPostgresProperties(properties).getProperties()));
			case SQLITE -> new SqlCloudEventsCursorRepository(
					HibernateUtil.createEntityManagerFromProperties(createSqliteProperties(properties).getProperties()));
			case MEMORY -> new InMemoryCloudEventsCursorRepository();
		};
	}

	private static PostgresProperties createPostgresProperties(ComponentProperties properties) {
		final String url = properties.getProperty(PersistenceProperties.POSTGRES_URL);
		final String username = properties.getProperty(PersistenceProperties.POSTGRES_USERNAME);
		final String password = properties.getProperty(PersistenceProperties.POSTGRES_PASSWORD);
		final boolean keepState = properties.getOptionalBoolean(PersistenceProperties.KEEP_STATE).orElse(DEFAULT_KEEP_STATE);
		return new PostgresProperties(url, username, password, keepState);
	}

	private static SqliteProperties createSqliteProperties(ComponentProperties properties) {
		final String pipelineName = properties.getPipelineName();
		final boolean keepState = properties.getOptionalBoolean(PersistenceProperties.KEEP_STATE).orElse(DEFAULT_KEEP_STATE);
		return properties.getOptionalProperty(PersistenceProperties.SQLITE_DIRECTORY)
				.map(directory -> new SqliteProperties(directory, pipelineName, keepState))
				.orElse(new SqliteProperties(pipelineName, keepState));
	}
}
