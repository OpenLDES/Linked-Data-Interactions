package org.openldes.ldi.changeevents;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFParser;
import org.openldes.ldi.entities.ChangeEventObjectStateEntity;

import javax.persistence.EntityManager;
import java.io.StringWriter;
import java.util.Optional;

/**
 * Keeps the {@link ObjectState} per object IRI in a SQL database, separately for each pipeline. The attributes are
 * stored as N-Triples.
 */
public class SqlObjectStateRepository implements ObjectStateRepository {
	private final EntityManager entityManager;
	private final String pipeline;

	public SqlObjectStateRepository(EntityManager entityManager, String pipeline) {
		this.entityManager = entityManager;
		this.pipeline = pipeline;
	}

	@Override
	public Optional<ObjectState> get(String objectIri) {
		try {
			var entity = entityManager.find(ChangeEventObjectStateEntity.class,
					new ChangeEventObjectStateEntity.Key(pipeline, objectIri));
			return Optional.ofNullable(entity).map(this::toState);
		} finally {
			// keep the persistence context empty: a managed entity per object would make memory and the dirty
			// check at every commit grow with the number of objects, and would serve stale rows
			entityManager.clear();
		}
	}

	@Override
	public void save(ObjectState state) {
		var entity = new ChangeEventObjectStateEntity(pipeline, state.objectIri(), state.lastEventId(),
				state.versionId(), state.deleted(), write(state.attributes()));
		var transaction = entityManager.getTransaction();
		transaction.begin();
		try {
			var merged = entityManager.merge(entity);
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

	private ObjectState toState(ChangeEventObjectStateEntity entity) {
		return new ObjectState(entity.getObjectIri(), entity.getLastEventId(), entity.getVersionId(),
				entity.isDeleted(), read(entity.getState()));
	}

	private static String write(Model model) {
		var writer = new StringWriter();
		RDFDataMgr.write(writer, model, Lang.NTRIPLES);
		return writer.toString();
	}

	private static Model read(String ntriples) {
		Model model = ModelFactory.createDefaultModel();
		if (ntriples != null && !ntriples.isBlank()) {
			RDFParser.fromString(ntriples, Lang.NTRIPLES).parse(model);
		}
		return model;
	}
}
