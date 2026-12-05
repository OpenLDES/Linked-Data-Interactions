package org.openldes.ldi;

import org.openldes.ldi.sparqlfunctions.*;
import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetOneToManyTransformer;
import org.apache.jena.query.*;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.function.FunctionRegistry;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Will modify the model based on the given SPARQL Construct Query.
 * <p>
 * For a member with named graphs, the query runs over all of its graphs, so its WHERE clause can match named graphs
 * with {@code GRAPH}. By default, every named graph in the result becomes a separate member, together with the
 * result's default graph. With {@code keepNamedGraphs}, the result is passed on as one member that keeps its named
 * graphs.
 */
public class SparqlConstructTransformer implements LdiDatasetOneToManyTransformer {

	private final Query query;
	private final boolean includeOriginal;
	private final boolean keepNamedGraphs;

	public SparqlConstructTransformer(Query query, boolean includeOriginal) {
		this(query, includeOriginal, false);
	}

	public SparqlConstructTransformer(Query query, boolean includeOriginal, boolean keepNamedGraphs) {
		this.query = query;
		this.includeOriginal = includeOriginal;
		this.keepNamedGraphs = keepNamedGraphs;
		initGeoFunctions();
	}

	/**
	 * @return true when named graphs in the result stay in one member, instead of each becoming a separate member
	 */
	public boolean keepsNamedGraphs() {
		return keepNamedGraphs;
	}

	@Override
	public List<Model> transform(Model linkedDataModel) {
		final Dataset dataset = queryDataset(linkedDataModel);
		final List<Model> result = extractModelsFromDataset(dataset);
		handleIncludeOriginal(result, linkedDataModel);
		return result;
	}

	@Override
	public List<Dataset> transformDataset(Dataset input) {
		final Dataset result;
		try (QueryExecution qexec = QueryExecutionFactory.create(query, input)) {
			result = qexec.execConstructDataset();
		}
		if (keepNamedGraphs) {
			if (includeOriginal) {
				addAllQuads(input, result);
			}
			return List.of(result);
		}
		final List<Dataset> members = extractModelsFromDataset(result).stream()
				.map(DatasetBridge::toDataset)
				.toList();
		if (includeOriginal && members.size() == 1) {
			addAllQuads(input, members.getFirst());
		}
		return members;
	}

	private static void addAllQuads(Dataset source, Dataset target) {
		final DatasetGraph targetGraph = target.asDatasetGraph();
		source.asDatasetGraph().find().forEachRemaining(targetGraph::add);
	}

	private Dataset queryDataset(Model linkedDataModel) {
		final var dataset = DatasetFactory.create(linkedDataModel);
		try (QueryExecution qexec = QueryExecutionFactory.create(query, dataset)) {
			return qexec.execConstructDataset();
		}
	}

	private void handleIncludeOriginal(List<Model> result, Model linkedDataModel) {
		if (includeOriginal && result.size() == 1) {
			result.get(0).add(linkedDataModel);
		}
	}

	private List<Model> extractModelsFromDataset(Dataset dataset) {

		if (hasMultipleModels(dataset)) {
			return splitDataset(dataset);
		} else {
			return List.of(dataset.getDefaultModel());
		}

	}

	private boolean hasMultipleModels(Dataset dataset) {
		return dataset.listNames().hasNext();
	}

	private List<Model> splitDataset(Dataset dataset) {
		List<Model> result = new ArrayList<>();
		Iterator<Resource> it = dataset.listModelNames();
		while (it.hasNext()) {
			Model namedModel = dataset.getNamedModel(it.next());
			namedModel.add(dataset.getDefaultModel());
			result.add(namedModel);
		}

		if (result.isEmpty()) {
			result.add(dataset.getDefaultModel());
		}

		return result;
	}

	private void initGeoFunctions() {
		FunctionRegistry functionRegistry = FunctionRegistry.get();
		functionRegistry.put(FirstCoordinate.NAME, FirstCoordinate.class);
		functionRegistry.put(LastCoordinate.NAME, LastCoordinate.class);
		functionRegistry.put(LineLength.NAME, LineLength.class);
		functionRegistry.put(MidPoint.NAME, MidPoint.class);
		functionRegistry.put(PointAtFromStart.NAME, PointAtFromStart.class);
		functionRegistry.put(DistanceFromStart.NAME, DistanceFromStart.class);
		functionRegistry.put(LineAtIndex.NAME, LineAtIndex.class);
	}
}
