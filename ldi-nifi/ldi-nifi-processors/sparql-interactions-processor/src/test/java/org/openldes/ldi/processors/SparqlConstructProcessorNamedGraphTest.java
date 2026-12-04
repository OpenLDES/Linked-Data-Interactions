package org.openldes.ldi.processors;

import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.nifi.util.MockFlowFile;
import org.apache.nifi.util.TestRunner;
import org.apache.nifi.util.TestRunners;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openldes.ldi.processors.config.CommonProperties.DATA_SOURCE_FORMAT;
import static org.openldes.ldi.processors.config.SparqlProcessorProperties.INCLUDE_ORIGINAL;
import static org.openldes.ldi.processors.config.SparqlProcessorProperties.KEEP_NAMED_GRAPHS;
import static org.openldes.ldi.processors.config.SparqlProcessorProperties.SPARQL_CONSTRUCT_QUERY;
import static org.openldes.ldi.processors.services.FlowManager.SUCCESS;

class SparqlConstructProcessorNamedGraphTest {
	private static final String MEMBER = """
			<http://ex/member> <http://ex/p> "default" .
			<http://ex/member> { <http://ex/member> <http://ex/q> "named" . }
			""";

	private TestRunner testRunner;

	@BeforeEach
	void init() {
		testRunner = TestRunners.newTestRunner(SparqlConstructProcessor.class);
		testRunner.setProperty(DATA_SOURCE_FORMAT, Lang.TRIG.getHeaderString());
	}

	@Test
	void queryMatchesNamedGraphs_andOriginalNamedGraphsAreKept() {
		testRunner.setProperty(INCLUDE_ORIGINAL, Boolean.TRUE.toString());
		testRunner.setProperty(SPARQL_CONSTRUCT_QUERY, """
				CONSTRUCT { ?s <http://ex/found> ?o } WHERE { GRAPH ?g { ?s <http://ex/q> ?o } }
				""");

		testRunner.enqueue(MEMBER);
		testRunner.run();

		final Dataset result = read(testRunner.getFlowFilesForRelationship(SUCCESS).getFirst());
		assertThat(result.getDefaultModel().size()).isEqualTo(2);
		assertThat(result.getNamedModel("http://ex/member").size()).isEqualTo(1);
	}

	@Test
	void namedGraphsInResult_areOneFlowFile_whenKept() {
		testRunner.setProperty(KEEP_NAMED_GRAPHS, Boolean.TRUE.toString());
		testRunner.setProperty(SPARQL_CONSTRUCT_QUERY, """
				CONSTRUCT { GRAPH <http://ex/a> { <http://ex/a> <http://ex/p> 1 } GRAPH <http://ex/b> { <http://ex/b> <http://ex/p> 2 } }
				WHERE { }
				""");

		testRunner.enqueue(MEMBER);
		testRunner.run();

		final List<MockFlowFile> flowFiles = testRunner.getFlowFilesForRelationship(SUCCESS);
		assertThat(flowFiles).hasSize(1);
		final Dataset result = read(flowFiles.getFirst());
		assertThat(result.getNamedModel("http://ex/a").size()).isEqualTo(1);
		assertThat(result.getNamedModel("http://ex/b").size()).isEqualTo(1);
	}

	@Test
	void namedGraphsInResult_areSplitIntoFlowFiles_byDefault() {
		testRunner.setProperty(SPARQL_CONSTRUCT_QUERY, """
				CONSTRUCT { GRAPH <http://ex/a> { <http://ex/a> <http://ex/p> 1 } GRAPH <http://ex/b> { <http://ex/b> <http://ex/p> 2 } }
				WHERE { }
				""");

		testRunner.enqueue(MEMBER);
		testRunner.run();

		assertThat(testRunner.getFlowFilesForRelationship(SUCCESS)).hasSize(2);
	}

	private static Dataset read(MockFlowFile flowFile) {
		return RDFParser.fromString(flowFile.getContent(), Lang.TRIG).toDataset();
	}
}
