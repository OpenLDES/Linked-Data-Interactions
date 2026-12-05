package org.openldes.ldi;

import org.openldes.ldi.exceptions.ObjectIdentifierException;
import org.apache.jena.graph.Node;
import org.apache.jena.query.Dataset;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.Quad;
import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOneToOneTransformer;
import org.apache.jena.rdf.model.*;

import java.util.*;

import static org.apache.jena.rdf.model.ResourceFactory.createProperty;

/**
 * Will transform a Version Object into a State Object.
 * Version identifiers are replaced in subjects, objects and graph names. Other graph names and blank-node
 * identities are preserved. Models are handled as datasets with only a default graph.
 * <p>
 * When a delete marker is configured, as with {@code ldes:versionDeletePath} and {@code ldes:versionDeleteObject} in
 * LDES 1.0, a version that carries this marker materialises to an empty state: its statements, including those of the
 * blank nodes it references, are left out of the result. For a member that is only the deleted version, the result is
 * an empty set of triples.
 */
public class VersionMaterialiser implements LdiDatasetOneToOneTransformer {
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
		return transform(DatasetBridge.toDataset(linkedDataModel)).getDefaultModel();
	}

	@Override
	public Dataset transformDataset(Dataset dataset) {
		return transform(dataset);
	}

	/**
	 * Materialises a dataset without flattening its graphs or modifying the input. When restricted to members,
	 * follows tree:member links, or the version subjects when processing an already extracted member without those
	 * links. A member's own named graph and descriptions of referenced blank nodes are included.
	 */
	public Dataset transform(Dataset dataset) {
		final Model union = DatasetBridge.readOnlyUnion(dataset);
		final Map<Node, Node> versionIds = getVersionIDEntityIDMap(union);
		final Set<Node> deletedVersions = getDeletedVersions(union, versionIds.keySet());
		final DatasetGraph source = dataset.asDatasetGraph();
		final Set<Quad> deletedQuads = describeMembers(source, deletedVersions);
		final Dataset result = DatasetBridge.createDataset();
		result.getPrefixMapping().setNsPrefixes(dataset.getPrefixMapping());
		final DatasetGraph target = result.asDatasetGraph();
		source.find().forEachRemaining(quad -> {
			if (!quad.getPredicate().equals(versionPredicate.asNode()) && !deletedQuads.contains(quad)) {
				target.add(Quad.create(
						Quad.isDefaultGraph(quad.getGraph()) ? quad.getGraph() : deversion(versionIds, quad.getGraph()),
						deversion(versionIds, quad.getSubject()), quad.getPredicate(),
						deversion(versionIds, quad.getObject())));
			}
		});
		if (!restrictToMembers) {
			return result;
		}
		final Set<Node> members = new HashSet<>();
		union.listObjectsOfProperty(createProperty(Tree.MEMBER.toString()))
				.filterKeep(RDFNode::isResource).forEachRemaining(member -> members.add(member.asNode()));
		if (members.isEmpty()) {
			members.addAll(versionIds.keySet());
		}
		final Set<Node> materialisedMembers = new HashSet<>();
		members.stream().filter(member -> !deletedVersions.contains(member))
				.map(member -> deversion(versionIds, member)).forEach(materialisedMembers::add);
		final Dataset restricted = DatasetBridge.createDataset();
		restricted.getPrefixMapping().setNsPrefixes(result.getPrefixMapping());
		describeMembers(target, materialisedMembers).forEach(restricted.asDatasetGraph()::add);
		return restricted;
	}

	private static Node deversion(Map<Node, Node> versionIds, Node node) {
		return versionIds.getOrDefault(node, node);
	}

	private Set<Node> getDeletedVersions(Model union, Set<Node> versions) {
		final Set<Node> deleted = new HashSet<>();
		if (versionDeleteObject != null) {
			for (Node version : versions) {
				if (union.contains(union.asRDFNode(version).asResource(), versionDeletePredicate, versionDeleteObject)) {
					deleted.add(version);
				}
			}
		}
		return deleted;
	}

	private Map<Node, Node> getVersionIDEntityIDMap(Model model) {
		Map<Node, Node> map = new HashMap<>();
		model.listStatements(null, versionPredicate, (RDFNode) null).forEach(memberStatement -> {
			if (!memberStatement.getObject().isResource()) {
				throw new ObjectIdentifierException(memberStatement);
			}
			map.put(memberStatement.getSubject().asNode(), memberStatement.getObject().asNode());
		});
		return map;
	}

	/**
	 * Collects descriptions across graphs, including a focus node's own named graph. Blank nodes reached through
	 * objects are expanded once, including any graph they name, so cross-graph references and cycles are preserved.
	 */
	private static Set<Quad> describeMembers(DatasetGraph source, Set<Node> members) {
		final Set<Quad> description = new HashSet<>();
		final Deque<Node> pending = new ArrayDeque<>(members);
		final Set<Node> visited = new HashSet<>();
		while (!pending.isEmpty()) {
			final Node focus = pending.pop();
			if (visited.add(focus)) {
				source.find(Node.ANY, focus, Node.ANY, Node.ANY)
						.forEachRemaining(quad -> addDescriptionQuad(quad, description, pending));
				source.find(focus, Node.ANY, Node.ANY, Node.ANY)
						.forEachRemaining(quad -> addDescriptionQuad(quad, description, pending));
			}
		}
		return description;
	}

	private static void addDescriptionQuad(Quad quad, Set<Quad> description, Deque<Node> pending) {
		if (description.add(quad) && quad.getObject().isBlank()) {
			pending.push(quad.getObject());
		}
	}
}
