package org.openldes.ldio.connector.groups;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;
import org.openldes.ldio.connector.PropertyType;

import static org.openldes.ldio.pipeline.persistence.PersistenceProperties.*;

/**
 * The {@link org.openldes.ldio.pipeline.persistence.PersistenceProperties} of connectors that keep state (memory,
 * sqlite or postgres). The postgres properties are only required with {@code state: postgres}, which the connectors
 * check themselves.
 */
@LdioPropertyGroup(
		id = "state-persistence",
		description = "Persistence of the connector's state",
		properties = {
				@LdioProperty(name = STATE, type = PropertyType.ENUM,
						description = "How the state should be persisted",
						defaultValue = "memory",
						example = "sqlite",
						allowedValues = {"memory", "sqlite", "postgres"}),
				@LdioProperty(name = KEEP_STATE, type = PropertyType.BOOLEAN,
						description = "Indicates if the state should be persisted on shutdown (n/a for in memory states)",
						defaultValue = "false",
						example = "false"),
				@LdioProperty(name = SQLITE_DIRECTORY,
						description = "Directory wherein the `.db` file can be saved, with state: sqlite",
						example = "/ldio/sqlite"),
				@LdioProperty(name = POSTGRES_URL,
						description = "JDBC URL of the Postgres database. Required with state: postgres",
						example = "jdbc:postgresql://test.postgres.database.azure.com:5432/sample"),
				@LdioProperty(name = POSTGRES_USERNAME,
						description = "Username used to connect to Postgres database. Required with state: postgres",
						example = "myUsername@test"),
				@LdioProperty(name = POSTGRES_PASSWORD, sensitive = true,
						description = "Password used to connect to Postgres database. Required with state: postgres",
						example = "myPassword")
		})
public final class StatePersistencePropertyGroup {
	private StatePersistencePropertyGroup() {
	}
}
