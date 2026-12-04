package org.openldes.ldi;

import org.openldes.ldi.exceptions.ObjectIdentifierException;
import org.openldes.ldi.types.LdiOneToOneTransformer;
import org.apache.jena.rdf.model.*;
import org.apache.jena.rdf.model.impl.StatementImpl;

import java.util.*;

import static org.apache.jena.rdf.model.ResourceFactory.createProperty;

/**
 * Will transform a Version Object into a State Object.
 * <p>
 * When a delete marker is configured, as with {@code ldes:versionDeletePath} and {@code ldes:versionDeleteObject} in
 * LDES 1.0, a version that carries this marker materialises to an empty state: its statements, including those of the
 * blank nodes it references, are left out of the result. For a member that is only the deleted version, the result is
 * an empty set of triples.
 */
public class VersionMaterialiser implements LdiOneToOneTransformer {
	private final Property versionPredicate;
	/**
	 * Represents whether only the statements of the node containing the versionOf property needs to be returned,
	 * including potential nested blank nodes
	 */
	private final boolean restrictToMembers;
	/**
	 * The property and object that mark a version as a delete, or null when deletes are not recognised
	 */
	private final Property versionDeletePredicate;
	private final RDFNode versionDeleteObject;

	public VersionMaterialiser(Property versionPredicate, boolean restrictToMembers) {
		this(versionPredicate, restrictToMembers, null, null);
	}

	/**
	 * @param versionDeletePredicate the property that marks a version as a delete, such as {@code rdf:type}
	 * @param versionDeleteObject    the object of that property for a delete, such as {@code as:Delete}. When null,
	 *                               deletes are not recognised and every version materialises to a state, as before.
	 */
	public VersionMaterialiser(Property versionPredicate, boolean restrictToMembers,
	                           Property versionDeletePredicate, RDFNode versionDeleteObject) {
		this.versionPredicate = versionPredicate;
		this.restrictToMembers = restrictToMembers;
		this.versionDeletePredicate = versionDeleteObject == null ? null : versionDeletePredicate;
		this.versionDeleteObject = versionDeletePredicate == null ? null : versionDeleteObject;
	}

	@Override
	public Model transform(Model linkedDataModel) {
		final Model versionMaterialisedModel = ModelFactory.createDefaultModel();

		Map<Resource, Resource> versionIDEntityIDMap = getVersionIDEntityIDMap(linkedDataModel, versionPredicate);
		Set<Statement> statementsOfDeletedVersions = getStatementsOfDeletedVersions(linkedDataModel);

		List<Statement> deversionedStatements = linkedDataModel.listStatements()
				.toList().stream()
				.filter(statement -> !statementsOfDeletedVersions.contains(statement))
				.filter(statement -> !statement.getPredicate().equals(versionPredicate)) // drop isVersionOf stmts
				.map(statement -> deversionStatement(versionIDEntityIDMap, statement))
				.toList();

		versionMaterialisedModel.add(deversionedStatements);

		if (restrictToMembers) {
			return reduceToLDESMemberOnlyModel(versionMaterialisedModel);
		}
		return versionMaterialisedModel;
	}

	private Statement deversionStatement(Map<Resource, Resource> versionIdEntityIdMap, Statement statement) {
		Resource subject = statement.getSubject();
		RDFNode object = statement.getObject();

		// Statement needs 'de-versioning', replacing the subject.
		if (versionIdEntityIdMap.containsKey(subject)) {
			subject = versionIdEntityIdMap.get(subject);
		}

		// Object references a versioned entity, replace it with the 'de-versioned'
		// identifier.
		if (statement.getObject().isResource()
			&& versionIdEntityIdMap.containsKey(object)) {
			object = versionIdEntityIdMap.get(object);
		}

		return new StatementImpl(subject, statement.getPredicate(), object);
	}

	/**
	 * @return the statements of every version marked as a delete, including those of the blank nodes it references
	 */
	private Set<Statement> getStatementsOfDeletedVersions(Model model) {
		if (versionDeleteObject == null) {
			return Set.of();
		}
		final Set<Statement> statements = new HashSet<>();
		final Deque<Resource> subjects = new ArrayDeque<>(
				model.listSubjectsWithProperty(versionDeletePredicate, versionDeleteObject).toList());
		final Set<Resource> visited = new HashSet<>();
		while (!subjects.isEmpty()) {
			final Resource subject = subjects.pop();
			if (visited.add(subject)) {
				model.listStatements(subject, null, (RDFNode) null).forEach(statement -> {
					statements.add(statement);
					if (statement.getObject().isAnon()) {
						subjects.push(statement.getObject().asResource());
					}
				});
			}
		}
		return statements;
	}

	private static Map<Resource, Resource> getVersionIDEntityIDMap(Model model, Property isVersionOfPredicate) {
		Map<Resource, Resource> map = new HashMap<>();
		model.listStatements(null, isVersionOfPredicate, (RDFNode) null).forEach(memberStatement -> {
			if (!memberStatement.getObject().isResource()) {
				throw new ObjectIdentifierException(memberStatement);
			}
			map.put(memberStatement.getSubject(), memberStatement.getObject().asResource());
		});
		return map;
	}

	/**
	 * Builds a model limited to statements about the ldes:member, including
	 * potential nested blank nodes.
	 * Excludes statements about referenced entities, provided as context.
	 *
	 * @param inputModel The model to reduce.
	 * @return The reduced model.
	 */
	private Model reduceToLDESMemberOnlyModel(Model inputModel) {
		Deque<Resource> subjectsOfIncludedStatements = new ArrayDeque<>();
		Model ldesMemberModel = ModelFactory.createDefaultModel();

		// LDES Member statements
		inputModel.listStatements(null, createProperty(Tree.MEMBER.toString()), (RDFNode) null)
				.forEach(memberStatement -> subjectsOfIncludedStatements.push((Resource) memberStatement.getObject()));

		/*
		 * LDES members can contain blank node references. All statements of those blank
		 * nodes
		 * need to be included in the output as well. Blank nodes can be nested,
		 * hence the need to keep track of them with a stack.
		 */
		while (!subjectsOfIncludedStatements.isEmpty()) {
			Resource subject = subjectsOfIncludedStatements.pop();
			inputModel.listStatements(subject, null, (RDFNode) null).forEach((Statement includedStatement) -> {
				ldesMemberModel.add(includedStatement);
				RDFNode object = includedStatement.getObject();
				if (object.isAnon()) {
					subjectsOfIncludedStatements.push(object.asResource());
				}
			});
		}
		return ldesMemberModel;
	}
}
