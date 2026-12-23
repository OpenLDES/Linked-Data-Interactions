package org.openldes.ldio;

import java.util.Optional;

public interface CloudEventsCursorRepository {
	Optional<CloudEventsCursor> get(String pipeline);

	void save(String pipeline, CloudEventsCursor cursor);

	void close();
}
