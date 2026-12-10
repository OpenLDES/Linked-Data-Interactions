package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.changeevents.ChangeEventVersionCreator;
import org.openldes.ldi.changeevents.ObjectStateRepository;
import org.openldes.ldio.pipeline.creation.LdioTransformer;

public class LdioChangeEventVersionCreator extends LdioTransformer {
	public static final String NAME = "Ldio:ChangeEventVersionCreator";

	private final ChangeEventVersionCreator creator;
	private final ObjectStateRepository repository;

	public LdioChangeEventVersionCreator(ChangeEventVersionCreator creator, ObjectStateRepository repository) {
		this.creator = creator;
		this.repository = repository;
	}

	@Override
	public synchronized void apply(Model model) {
		// one event at a time from prepare to commit. The state is saved only after the next components accepted the
		// versions: if they throw, nothing is saved and the event is applied again when it is re-read.
		// Exceptions (state store, next components) are not caught: the pipeline stops instead of skipping the event.
		final var prepared = creator.prepare(model);
		prepared.versions().forEach(this::next);
		creator.commit(prepared);
	}

	public void shutdown() {
		repository.close();
	}
}
