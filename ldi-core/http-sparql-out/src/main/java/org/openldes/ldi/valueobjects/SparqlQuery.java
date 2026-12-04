package org.openldes.ldi.valueobjects;

import org.apache.jena.graph.Node;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.sparql.core.DatasetGraph;

import java.util.ArrayList;
import java.util.List;

public class SparqlQuery {
	private final InsertFunction insertFunction;
	private final DeleteFunction deleteFunction;

	public SparqlQuery(InsertFunction insertFunction, DeleteFunction deleteFunction) {
		this.insertFunction = insertFunction;
		this.deleteFunction = deleteFunction;
	}

	public String getQueryForModel(Model model) {
		final List<String> subjects = model.listSubjects()
				.filterDrop(RDFNode::isAnon)
				.mapWith(RDFNode::asResource)
				.mapWith(Resource::getURI)
				.toList();

		return deleteFunction.createQueryForResources(subjects).orElse("") + "\n" + insertFunction.createQuery(model);
	}

	/**
	 * Creates the update for a dataset with named graphs. Its default graph is written exactly as by
	 * {@link #getQueryForModel(Model)}. Every named graph is inserted in the graph with the same name; when existing
	 * data must be replaced, that graph is dropped first.
	 *
	 * @throws IllegalArgumentException when a graph is named by a blank node, which SPARQL can not write
	 */
	public String getQueryForDataset(Dataset dataset) {
		final List<String> operations = new ArrayList<>();
		final Model defaultModel = dataset.getDefaultModel();
		if (!defaultModel.isEmpty()) {
			operations.add(getQueryForModel(defaultModel));
		}
		final DatasetGraph datasetGraph = dataset.asDatasetGraph();
		datasetGraph.listGraphNodes().forEachRemaining(graphName -> {
			final String graph = toGraphIri(graphName);
			if (deleteFunction.isEnabled()) {
				operations.add("DROP SILENT GRAPH %s".formatted(graph));
			}
			final String triples = RDFWriter.source(datasetGraph.getGraph(graphName)).lang(Lang.NTRIPLES).asString();
			operations.add("INSERT DATA { GRAPH %s { %s } }".formatted(graph, triples));
		});
		return String.join(" ;\n", operations);
	}

	private static String toGraphIri(Node graphName) {
		if (!graphName.isURI()) {
			throw new IllegalArgumentException("Named graph %s is named by a blank node, which can not be written with SPARQL. Enable skolemisation to write it."
					.formatted(graphName));
		}
		return "<%s>".formatted(graphName.getURI());
	}
}
