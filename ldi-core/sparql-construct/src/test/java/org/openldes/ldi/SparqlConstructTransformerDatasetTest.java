package org.openldes.ldi;

import org.apache.jena.query.Dataset;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.types.DatasetBridge;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SparqlConstructTransformerDatasetTest {
	private static final String MEMBER = """
			<http://ex/member> <http://ex/p> "default" .
			<http://ex/member> { <http://ex/member> <http://ex/q> "named" . }
			""";

	private static Dataset member() {
		return RDFParser.fromString(MEMBER, Lang.TRIG).toDataset();
	}

	@Test
	void whereClauseMatchesNamedGraphsOfTheMember() {
		final var query = QueryFactory.create("""
				CONSTRUCT { ?s <http://ex/found> ?o }
				WHERE { GRAPH ?g { ?s <http://ex/q> ?o } }
				""");

		final List<Dataset> result = new SparqlConstructTransformer(query, false).transformDataset(member());

		assertEquals(1, result.size());
		assertEquals(1, result.getFirst().getDefaultModel().size());
		assertFalse(DatasetBridge.hasNamedGraphs(result.getFirst()));
	}

	@Test
	void namedGraphsInResultAreSplitByDefault() {
		final var query = QueryFactory.create("""
				CONSTRUCT { GRAPH <http://ex/a> { <http://ex/a> <http://ex/p> 1 } GRAPH <http://ex/b> { <http://ex/b> <http://ex/p> 2 } }
				WHERE { }
				""");

		final List<Dataset> result = new SparqlConstructTransformer(query, false).transformDataset(member());

		assertEquals(2, result.size());
		result.forEach(dataset -> assertFalse(DatasetBridge.hasNamedGraphs(dataset)));
	}

	@Test
	void namedGraphsInResultAreKept_whenConfigured() {
		final var query = QueryFactory.create("""
				CONSTRUCT { GRAPH <http://ex/a> { <http://ex/a> <http://ex/p> 1 } GRAPH <http://ex/b> { <http://ex/b> <http://ex/p> 2 } }
				WHERE { }
				""");

		final List<Dataset> result = new SparqlConstructTransformer(query, false, true).transformDataset(member());

		assertEquals(1, result.size());
		assertEquals(1, result.getFirst().getNamedModel("http://ex/a").size());
		assertEquals(1, result.getFirst().getNamedModel("http://ex/b").size());
	}

	@Test
	void includeOriginalKeepsTheOriginalNamedGraphs() {
		final var query = QueryFactory.create("CONSTRUCT { <http://ex/x> <http://ex/p> 1 } WHERE { }");

		final Dataset result = new SparqlConstructTransformer(query, true).transformDataset(member()).getFirst();

		assertEquals(2, result.getDefaultModel().size());
		assertEquals(1, result.getNamedModel("http://ex/member").size());
	}

	@Test
	void modelWithoutNamedGraphsGivesSameResultOnBothPaths() {
		final var query = QueryFactory.create("CONSTRUCT { ?s <http://ex/copy> ?o } WHERE { ?s ?p ?o }");
		final var transformer = new SparqlConstructTransformer(query, true);
		final Model model = RDFParser.fromString("<http://ex/s> <http://ex/p> 1 .", Lang.TURTLE).toModel();

		final Model viaModel = transformer.transform(model).getFirst();
		final Model viaDataset = transformer.transformDataset(DatasetBridge.toDataset(model)).getFirst().getDefaultModel();

		assertTrue(viaModel.isIsomorphicWith(viaDataset));
	}
}
