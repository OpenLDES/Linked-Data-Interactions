package org.openldes.ldi.changeevents;

import java.util.Optional;

/**
 * Keeps the {@link ObjectState} per object IRI.
 */
public interface ObjectStateRepository {

	Optional<ObjectState> get(String objectIri);

	void save(ObjectState state);

	/**
	 * Clean up the resources, should be called when the repository is not used anymore
	 */
	void close();
}
