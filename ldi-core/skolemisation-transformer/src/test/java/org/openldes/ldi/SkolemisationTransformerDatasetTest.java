package org.openldes.ldi;

import org.apache.jena.graph.Node;
import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.sparql.core.Quad;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class SkolemisationTransformerDatasetTest {
	private final SkolemisationTransformer transformer = new SkolemisationTransformer("http://example.org");

	@Test
	void blankNodesAreSkolemisedConsistentlyAcrossGraphs_includingGraphNames() {
		final Dataset input = RDFParser.fromString("""
				<http://ex/member> <http://ex/p> _:b .
				_:g { _:b <http://ex/q> "in blank graph" . }
				<http://ex/named> { _:b <http://ex/r> "in named graph" . }
				""", Lang.TRIG).toDataset();

		final Dataset result = transformer.transformDataset(input);

		final List<Quad> quads = result.asDatasetGraph().stream().toList();
		assertEquals(3, quads.size());
		assertTrue(quads.stream().noneMatch(q -> q.getGraph().isBlank() || q.getSubject().isBlank() || q.getObject().isBlank()));
		final Set<Node> skolemisedB = quads.stream()
				.flatMap(q -> List.of(q.getSubject(), q.getObject()).stream())
				.filter(node -> node.isURI() && node.getURI().contains("/.well-known/genid/"))
				.collect(Collectors.toSet());
		assertEquals(1, skolemisedB.size());
		final List<String> graphNames = new java.util.ArrayList<>();
		result.asDatasetGraph().listGraphNodes().forEachRemaining(graphName -> graphNames.add(graphName.getURI()));
		assertEquals(2, graphNames.size());
		assertTrue(graphNames.contains("http://ex/named"));
		assertTrue(graphNames.stream().anyMatch(name -> name.startsWith("http://example.org/.well-known/genid/")));
	}
}
