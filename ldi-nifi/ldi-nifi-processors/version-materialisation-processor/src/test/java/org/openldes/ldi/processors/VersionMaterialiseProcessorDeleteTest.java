package org.openldes.ldi.processors;

import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.nifi.util.MockFlowFile;
import org.apache.nifi.util.TestRunner;
import org.apache.nifi.util.TestRunners;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openldes.ldi.processors.config.VersionMaterialisationProcessorProperties.VERSION_DELETE_OBJECT;
import static org.openldes.ldi.processors.services.FlowManager.SUCCESS;

class VersionMaterialiseProcessorDeleteTest {
	private static final String DELETE = """
			<http://ex/entity#v2> a <https://www.w3.org/ns/activitystreams#Delete> ;
				<http://purl.org/dc/terms/isVersionOf> <http://ex/entity> .
			""";

	private TestRunner testRunner;

	@BeforeEach
	void init() {
		testRunner = TestRunners.newTestRunner(VersionMaterialiseProcessor.class);
	}

	@Test
	void deleteMaterialisesToAnEmptySetOfTriples_whenDeleteObjectIsSet() {
		testRunner.setProperty(VERSION_DELETE_OBJECT, "https://www.w3.org/ns/activitystreams#Delete");

		testRunner.enqueue(DELETE, Map.of("mime.type", "text/turtle"));
		testRunner.run();

		assertThat(resultSize()).isZero();
	}

	@Test
	void deleteMaterialisesToAState_whenDeleteObjectIsNotSet() {
		testRunner.enqueue(DELETE, Map.of("mime.type", "text/turtle"));
		testRunner.run();

		assertThat(resultSize()).isEqualTo(1);
	}

	private long resultSize() {
		final MockFlowFile flowFile = testRunner.getFlowFilesForRelationship(SUCCESS).getFirst();
		return RDFParser.fromString(flowFile.getContent(), Lang.TURTLE).toModel().size();
	}
}
