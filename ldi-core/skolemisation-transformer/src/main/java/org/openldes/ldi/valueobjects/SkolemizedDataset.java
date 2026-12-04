package org.openldes.ldi.valueobjects;

import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.query.Dataset;
import org.apache.jena.query.DatasetFactory;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.apache.jena.sparql.core.Quad;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Replaces the blank nodes of every graph in a dataset, and blank nodes that name a graph, by skolem IRIs.
 */
public class SkolemizedDataset {
	private final String skolemUriTemplate;
	private final Dataset dataset;
	private final Map<Node, Node> bnodes = new HashMap<>();

	public SkolemizedDataset(String skolemUriTemplate, Dataset dataset) {
		this.skolemUriTemplate = skolemUriTemplate;
		this.dataset = dataset;
	}

	public Dataset getDataset() {
		final DatasetGraph source = dataset.asDatasetGraph();
		if (!hasBNodes(source)) {
			return dataset;
		}
		final DatasetGraph target = DatasetGraphFactory.create();
		target.prefixes().putAll(source.prefixes());
		source.find().forEachRemaining(quad -> target.add(skolemize(quad)));
		return DatasetFactory.wrap(target);
	}

	private boolean hasBNodes(DatasetGraph source) {
		return source.stream().anyMatch(quad -> quad.getGraph().isBlank()
				|| quad.getSubject().isBlank() || quad.getObject().isBlank());
	}

	private Quad skolemize(Quad quad) {
		return Quad.create(skolemize(quad.getGraph()), skolemize(quad.getSubject()), quad.getPredicate(),
				skolemize(quad.getObject()));
	}

	private Node skolemize(Node node) {
		if (!node.isBlank()) {
			return node;
		}
		return bnodes.computeIfAbsent(node, bnode -> NodeFactory.createURI(skolemUriTemplate.formatted(UUID.randomUUID())));
	}
}
