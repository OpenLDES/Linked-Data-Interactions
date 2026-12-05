package org.openldes.ldi;

import org.openldes.ldi.exceptions.SinkFailedException;
import org.openldes.ldi.services.JenaToRDF4JConverter;
import org.openldes.ldi.services.ModelSubjectsExtractor;
import org.openldes.ldi.valueobjects.RepositorySinkConnection;
import org.apache.jena.graph.Node;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.sparql.core.DatasetGraph;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.openldes.ldi.types.DatasetBridge;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.repository.manager.RemoteRepositoryManager;
import org.eclipse.rdf4j.repository.manager.RepositoryManager;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Component that will write linked data models to a specified triples store or RDF repository
 */
public class RepositorySink {
	private static final Pattern SKOLEM_PATTERN = Pattern.compile(".*/.well-known/genid/.*");
	private final RepositorySinkConnection repositorySinkConnection;

	public RepositorySink(String hostUrl, String repositoryId, String namedGraph) {
		this(new RemoteRepositoryManager(hostUrl), repositoryId, namedGraph);
	}

	public RepositorySink(RepositoryManager repositoryManager, String repositoryId, String namedGraph) {
		this.repositorySinkConnection = new RepositorySinkConnection(repositoryManager, repositoryId, namedGraph);
	}

	protected RepositorySinkConnection getRepositoryConnection() {
		return repositorySinkConnection;
	}

	public void process(List<Model> jenaModels) {
		synchronized (repositorySinkConnection) {
			try {
				jenaModels.stream().map(JenaToRDF4JConverter::convert).forEach(updateModel -> {
					deleteEntity(updateModel);
					repositorySinkConnection.add(updateModel);
				});
				repositorySinkConnection.commit();
			} catch (Exception e) {
				repositorySinkConnection.rollback();
				throw new SinkFailedException(e);
			}
		}
	}

	/**
	 * Writes members that may hold named graphs. The default graph of each member is written exactly as by
	 * {@link #process(List)}. Every named graph replaces the contents of the graph with the same name in the
	 * repository.
	 */
	public void processDatasets(List<Dataset> datasets) {
		if (datasets.stream().noneMatch(DatasetBridge::hasNamedGraphs)) {
			process(datasets.stream().map(Dataset::getDefaultModel).toList());
			return;
		}
		synchronized (repositorySinkConnection) {
			try {
				datasets.forEach(this::addDataset);
				repositorySinkConnection.commit();
			} catch (Exception e) {
				repositorySinkConnection.rollback();
				throw new SinkFailedException(e);
			}
		}
	}

	private void addDataset(Dataset dataset) {
		final Model defaultModel = dataset.getDefaultModel();
		if (!defaultModel.isEmpty()) {
			final org.eclipse.rdf4j.model.Model updateModel = JenaToRDF4JConverter.convert(defaultModel);
			deleteEntity(updateModel);
			repositorySinkConnection.add(updateModel);
		}
		final DatasetGraph datasetGraph = dataset.asDatasetGraph();
		datasetGraph.listGraphNodes().forEachRemaining(graphName -> repositorySinkConnection.replaceGraph(
				toResource(graphName),
				JenaToRDF4JConverter.convert(ModelFactory.createModelForGraph(datasetGraph.getGraph(graphName)))));
	}

	private static Resource toResource(Node graphName) {
		return graphName.isURI()
				? SimpleValueFactory.getInstance().createIRI(graphName.getURI())
				: SimpleValueFactory.getInstance().createBNode(graphName.getBlankNodeLabel());
	}

	public void closeConnection() {
		repositorySinkConnection.close();
	}

	public void shutdown() {
		repositorySinkConnection.shutdown();
	}

	protected void deleteEntity(org.eclipse.rdf4j.model.Model model) {
		getAllSubjectsFromModel(model)
				.forEach(subject -> repositorySinkConnection.remove(subject, null, null));
	}

	private Set<Resource> getAllSubjectsFromModel(org.eclipse.rdf4j.model.Model model) {
		final Set<Resource> subjects = ModelSubjectsExtractor.extractSubjects(model);
		final Deque<Resource> subjectStack = new ArrayDeque<>(subjects);

		while (!subjectStack.isEmpty()) {
			Resource subject = subjectStack.pop();

			repositorySinkConnection.getStatements(subject, null, null).forEach(statement -> {
				Value object = statement.getObject();
				if (object.isBNode()) {
					Resource bnode = (Resource) object;
					subjectStack.push(bnode);
					subjects.add(bnode);
				}
				if (SKOLEM_PATTERN.matcher(object.stringValue()).matches()) {
					Resource bnode = (Resource) object;
					subjectStack.push(bnode);
					subjects.add(bnode);
				}
			});

		}
		return subjects;
	}
}
