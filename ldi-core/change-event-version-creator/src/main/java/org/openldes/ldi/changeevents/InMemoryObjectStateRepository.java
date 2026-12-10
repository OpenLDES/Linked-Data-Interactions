package org.openldes.ldi.changeevents;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryObjectStateRepository implements ObjectStateRepository {
	private final Map<String, ObjectState> states = new ConcurrentHashMap<>();

	@Override
	public Optional<ObjectState> get(String objectIri) {
		return Optional.ofNullable(states.get(objectIri));
	}

	@Override
	public void save(ObjectState state) {
		states.put(state.objectIri(), state);
	}

	@Override
	public void close() {
		states.clear();
	}
}
