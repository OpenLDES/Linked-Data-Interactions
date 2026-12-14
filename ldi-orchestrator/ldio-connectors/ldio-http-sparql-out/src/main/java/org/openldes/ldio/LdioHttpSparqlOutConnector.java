package org.openldes.ldio;

import org.openldes.ldi.HttpSparqlOut;
import org.openldes.ldi.SkolemisationTransformer;
import org.openldes.ldi.factory.DeleteFunctionBuilder;
import org.openldes.ldi.factory.InsertFunctionBuilder;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.skolemisation.EmptySkolemizer;
import org.openldes.ldi.skolemisation.Skolemizer;
import org.openldes.ldi.skolemisation.SkolemizerImpl;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldi.valueobjects.DeleteFunction;
import org.openldes.ldi.valueobjects.InsertFunction;
import org.openldes.ldi.valueobjects.SparqlQuery;
import org.openldes.ldio.config.LdioHttpSparqlOutProperties;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.requestexecutor.HttpRequesterPropertyGroup;
import org.openldes.ldio.requestexecutor.LdioRequestExecutorSupplier;

import static org.openldes.ldio.LdioHttpSparqlOut.NAME;
import static org.openldes.ldio.config.LdioHttpSparqlOutProperties.*;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Writes the model to a SPARQL host, e.g. Virtuoso, with SPARQL update queries.",
		properties = {
				@LdioProperty(name = ENDPOINT, required = true,
						description = "The url of the sparql host",
						example = "http://localhost:8890/sparql",
						supportedValues = "URL"),
				@LdioProperty(name = GRAPH,
						description = "The graph whereto must be written",
						example = "http://example.graph.com"),
				@LdioProperty(name = SKOLEMISATION_SKOLEM_DOMAIN,
						description = "If the skolem domain is set, skolemisation will be triggered before the triples are written to the sparql host",
						example = "http://example.org",
						supportedValues = "Any valid IRI"),
				@LdioProperty(name = REPLACEMENT_ENABLED, type = PropertyType.BOOLEAN,
						description = "Whether the old nodes must be replaced by the new ones",
						defaultValue = "" + DEFAULT_REPLACEMENT_ENABLED,
						example = "false"),
				@LdioProperty(name = REPLACEMENT_DEPTH, type = PropertyType.INTEGER,
						description = "How deep the default delete query must delete nested nodes from the existing subject, will be ignored if `replacement.deleteFunction` is set",
						defaultValue = "" + DEFAULT_REPLACEMENT_DEPTH,
						example = "15"),
				@LdioProperty(name = REPLACEMENT_DELETE_FUNCTION,
						description = "If this property is set, then the default delete function will be overridden with this delete function",
						example = "`DELETE { ?s ?p ?o }  WHERE { ?s ?p ?o }`")
		},
		propertyGroups = HttpRequesterPropertyGroup.class)
public class LdioHttpSparqlOutConnector implements LdioOutputConfigurator {

	@Override
	public LdiOutput configure(ComponentProperties properties) {
		final LdioHttpSparqlOutProperties httpSparqlOutProperties = new LdioHttpSparqlOutProperties(properties);
		final DeleteFunction deleteFunction = createDeleteFunction(httpSparqlOutProperties);
		final InsertFunction insertFunction = httpSparqlOutProperties.getGraph()
				.map(InsertFunctionBuilder::withGraph)
				.orElseGet(InsertFunctionBuilder::create)
				.build();
		final Skolemizer skolemizer = httpSparqlOutProperties.getSkolemisationDomain()
				.map(SkolemisationTransformer::new)
				.map(skolemisationTransformer -> (Skolemizer) new SkolemizerImpl(skolemisationTransformer))
				.orElseGet(EmptySkolemizer::new);
		final RequestExecutor requestExecutor = new LdioRequestExecutorSupplier().getRequestExecutor(properties);

		final SparqlQuery sparqlQuery = new SparqlQuery(insertFunction, deleteFunction);
		final HttpSparqlOut httpSparqlOut = new HttpSparqlOut(httpSparqlOutProperties.getEndpoint(), sparqlQuery, skolemizer, requestExecutor);

		return new LdioHttpSparqlOut(httpSparqlOut);
	}

	private static DeleteFunction createDeleteFunction(LdioHttpSparqlOutProperties properties) {
		if (!properties.isReplacementEnabled()) {
			return DeleteFunctionBuilder.disabled();
		}
		return properties.getReplacementDeleteFunction()
				.map(DeleteFunction::ofQuery)
				.orElseGet(() -> properties.getGraph()
						.map(DeleteFunctionBuilder::withGraph)
						.orElseGet(DeleteFunctionBuilder::create)
						.withDepth(properties.getReplacementDepth())
				);
	}
}
