package org.openldes.ldi.types;

import org.apache.jena.graph.compose.MultiUnion;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Moves RDF between the {@link Model} based and the {@link Dataset} based LDI component interfaces.
 * <p>
 * Pipelines carry a {@link Dataset}, so named graphs can travel along with a member. Components that only implement
 * the {@link Model} based interfaces keep receiving exactly what they received before named graphs were supported:
 * <ul>
 *     <li>RDF without named graphs is handed over as the very same {@link Model} instance it was created from,
 *     so nothing is copied and nothing changes for these components;</li>
 *     <li>RDF with named graphs is handed over as its default graph only. The named graphs are dropped from that
 *     component onwards, and a warning is logged once per component class.</li>
 * </ul>
 * Components that understand named graphs implement {@link LdiDatasetAdapter}, {@link LdiDatasetOneToOneTransformer},
 * {@link LdiDatasetOneToManyTransformer} or {@link LdiDatasetOutput}; the dispatch methods in this class then hand
 * them the full dataset.
 */
public final class DatasetBridge {
	private static final Logger log = LoggerFactory.getLogger(DatasetBridge.class);
	private static final Set<Class<?>> warnedComponents = ConcurrentHashMap.newKeySet();

	private DatasetBridge() {
	}

	/**
	 * Wraps a model as the default graph of a dataset, without copying it.
	 * {@link #toModel(Dataset, Object)} returns the same model instance again.
	 */
	public static Dataset toDataset(Model model) {
		return new ModelBackedDataset(model);
	}

	/**
	 * Creates an empty dataset to parse RDF into, as in {@code RDFParser...parse(DatasetBridge.createDataset())}.
	 * <p>
	 * Its default graph is a {@link ModelFactory#createDefaultModel() default model}, the same kind of model that
	 * {@code RDFParser.toModel()} parses into. Content without named graphs therefore ends up in the same kind of model
	 * as before named graphs were supported, which, unlike {@code RDFParser.toDataset()}, keeps the order in which its
	 * statements are listed.
	 */
	public static Dataset createDataset() {
		return toDataset(ModelFactory.createDefaultModel());
	}

	/**
	 * @return true when the dataset holds at least one named graph, whether named by an IRI or a blank node
	 */
	public static boolean hasNamedGraphs(Dataset dataset) {
		return dataset.asDatasetGraph().listGraphNodes().hasNext();
	}

	/**
	 * Returns the default graph of the dataset as a model, to be handed to a component that only understands models.
	 * When the dataset holds named graphs, these are not part of the returned model, and a warning is logged the first
	 * time this happens for the given component's class.
	 *
	 * @param dataset   the dataset to convert
	 * @param component the component that will receive the model, used in the warning
	 */
	public static Model toModel(Dataset dataset, Object component) {
		if (hasNamedGraphs(dataset) && component != null && warnedComponents.add(component.getClass())) {
			log.atWarn().log("{} does not support named graphs: it only receives the default graph of each member, " +
					"and named graphs are dropped from this component onwards in the pipeline.",
					component.getClass().getName());
		}
		return dataset.getDefaultModel();
	}

	/**
	 * Returns a read-only view on the default graph and all named graphs of the dataset together, without copying
	 * them. Use it to look something up in a member, such as its identifier or timestamp, wherever it is stated.
	 * Unlike {@link Dataset#getUnionModel()}, it includes the default graph.
	 */
	public static Model readOnlyUnion(Dataset dataset) {
		if (!hasNamedGraphs(dataset)) {
			return dataset.getDefaultModel();
		}
		final DatasetGraph datasetGraph = dataset.asDatasetGraph();
		final MultiUnion union = new MultiUnion();
		union.addGraph(datasetGraph.getDefaultGraph());
		datasetGraph.listGraphNodes().forEachRemaining(graphName -> union.addGraph(datasetGraph.getGraph(graphName)));
		return ModelFactory.createModelForGraph(union);
	}

	/**
	 * Passes the dataset to the adapter's dataset method when it has one, otherwise wraps every model it returns.
	 */
	public static Stream<Dataset> apply(LdiAdapter adapter, LdiAdapter.Content content) {
		if (adapter instanceof LdiDatasetAdapter datasetAdapter) {
			return datasetAdapter.applyDataset(content);
		}
		return adapter.apply(content).map(DatasetBridge::toDataset);
	}

	/**
	 * Passes the dataset to the transformer's dataset method when it has one, otherwise passes it the default graph.
	 */
	public static Dataset transform(LdiOneToOneTransformer transformer, Dataset dataset) {
		if (transformer instanceof LdiDatasetOneToOneTransformer datasetTransformer) {
			return datasetTransformer.transformDataset(dataset);
		}
		return toDataset(transformer.transform(toModel(dataset, transformer)));
	}

	/**
	 * Passes the dataset to the transformer's dataset method when it has one, otherwise passes it the default graph.
	 */
	public static List<Dataset> transform(LdiOneToManyTransformer transformer, Dataset dataset) {
		if (transformer instanceof LdiDatasetOneToManyTransformer datasetTransformer) {
			return datasetTransformer.transformDataset(dataset);
		}
		return transformer.transform(toModel(dataset, transformer)).stream().map(DatasetBridge::toDataset).toList();
	}

	/**
	 * Passes the dataset to the output's dataset method when it has one, otherwise passes it the default graph.
	 */
	public static void accept(LdiOutput output, Dataset dataset) {
		if (output instanceof LdiDatasetOutput datasetOutput) {
			datasetOutput.acceptDataset(dataset);
		} else {
			output.accept(toModel(dataset, output));
		}
	}

	/**
	 * A dataset whose default graph is a given model, returning that same model instance as its default model.
	 */
	private static final class ModelBackedDataset extends DatasetImpl {
		private final Model model;

		private ModelBackedDataset(Model model) {
			super(model);
			this.model = model;
		}

		@Override
		public Model getDefaultModel() {
			return model;
		}
	}
}
