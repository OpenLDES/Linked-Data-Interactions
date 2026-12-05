package org.openldes.ldi.processors;

import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.sparql.util.IsoMatcher;
import org.apache.nifi.util.MockFlowFile;
import org.apache.nifi.util.TestRunner;
import org.apache.nifi.util.TestRunners;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openldes.ldi.processors.config.VersionMaterialisationProcessorProperties.RESTRICT_TO_MEMBERS;
import static org.openldes.ldi.processors.config.VersionMaterialisationProcessorProperties.VERSION_DELETE_OBJECT;
import static org.openldes.ldi.processors.services.FlowManager.SUCCESS;

class VersionMaterialiseProcessorDatasetTest {
	@ParameterizedTest
	@ValueSource(strings = {"application/trig", "application/n-quads", "application/ld+json"})
	void materialisationKeepsNamedGraphsAndSharedBlankNodes(String contentType) {
		Lang lang = org.apache.jena.riot.RDFLanguages.contentTypeToLang(contentType);
		Dataset input = trig("""
				<http://ex/v1> <http://purl.org/dc/terms/isVersionOf> <http://ex/entity> ;
				    <http://ex/detail> _:detail .
				<http://ex/v1> { <http://ex/item> <http://ex/detail> _:detail .
				                _:detail <http://ex/name> "payload" . }
				""");
		TestRunner runner = TestRunners.newTestRunner(VersionMaterialiseProcessor.class);
		runner.setProperty(RESTRICT_TO_MEMBERS, "true");
		runner.enqueue(RDFWriter.source(input).lang(lang).asString(), Map.of("mime.type", contentType));

		runner.run();

		runner.assertAllFlowFilesTransferred(SUCCESS, 1);
		MockFlowFile flowFile = runner.getFlowFilesForRelationship(SUCCESS).getFirst();
		flowFile.assertAttributeEquals("mime.type", lang.getContentType().toHeaderString());
		Dataset result = RDFParser.fromString(flowFile.getContent(), lang).toDataset();
		Dataset expected = trig("""
				<http://ex/entity> <http://ex/detail> _:detail .
				<http://ex/entity> { <http://ex/item> <http://ex/detail> _:detail .
				                    _:detail <http://ex/name> "payload" . }
				""");
		assertThat(IsoMatcher.isomorphic(result.asDatasetGraph(), expected.asDatasetGraph())).isTrue();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void deleteMarkersInNamedGraphsRemoveTheirPayload(boolean restrict) {
		TestRunner runner = TestRunners.newTestRunner(VersionMaterialiseProcessor.class);
		runner.setProperty(RESTRICT_TO_MEMBERS, Boolean.toString(restrict));
		runner.setProperty(VERSION_DELETE_OBJECT, "https://www.w3.org/ns/activitystreams#Delete");
		runner.enqueue("""
				<http://ex/v2> <http://purl.org/dc/terms/isVersionOf> <http://ex/entity> .
				<http://ex/v2> { <http://ex/v2> a <https://www.w3.org/ns/activitystreams#Delete> .
				                <http://ex/item> <http://ex/name> "removed" . }
				""", Map.of("mime.type", "application/trig"));

		runner.run();

		runner.assertAllFlowFilesTransferred(SUCCESS, 1);
		assertThat(trig(runner.getFlowFilesForRelationship(SUCCESS).getFirst().getContent()).isEmpty()).isTrue();
	}

	private static Dataset trig(String content) {
		return RDFParser.fromString(content, Lang.TRIG).toDataset();
	}
}
