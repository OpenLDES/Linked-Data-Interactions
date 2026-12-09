package org.openldes.ldio;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryCloudEventsCursorRepository implements CloudEventsCursorRepository {
	private final Map<String, CloudEventsCursor> cursors = new ConcurrentHashMap<>();

	@Override
	public Optional<CloudEventsCursor> get(String pipeline) {
		return Optional.ofNullable(cursors.get(pipeline));
	}

	@Override
	public void save(String pipeline, CloudEventsCursor cursor) {
		cursors.put(pipeline, cursor);
	}

	@Override
	public void close() {
		cursors.clear();
	}
}
