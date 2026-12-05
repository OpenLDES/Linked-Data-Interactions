package org.openldes.ldi;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.sparql.util.IsoMatcher;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openldes.ldi.exceptions.ObjectIdentifierException;
import org.openldes.ldi.types.DatasetBridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

class VersionMaterialiserDatasetTest {
	private static final String PREFIXES = """
			@prefix ex: <http://ex/> .
			@prefix dct: <http://purl.org/dc/terms/> .
			@prefix tree: <https://w3id.org/tree#> .
			@prefix as: <https://www.w3.org/ns/activitystreams#> .
			""";

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void rewritesVersionIdentifiersAcrossGraphsAndPreservesSharedBlankNodes(boolean restrict) {
		Dataset input = trig("""
				ex:v1 dct:isVersionOf ex:entity ; ex:detail _:detail .
				ex:v1 { ex:item ex:owner ex:v1 ; ex:detail _:detail . }
				ex:other { _:detail ex:name "shared" ; ex:back ex:v1 . }
				""");
		Dataset snapshot = trig("""
				ex:v1 dct:isVersionOf ex:entity ; ex:detail _:detail .
				ex:v1 { ex:item ex:owner ex:v1 ; ex:detail _:detail . }
				ex:other { _:detail ex:name "shared" ; ex:back ex:v1 . }
				""");

		Dataset result = materialiser(restrict).transform(input);

		assertDataset(result, """
				ex:entity ex:detail _:detail .
				ex:entity { ex:item ex:owner ex:entity ; ex:detail _:detail . }
				ex:other { _:detail ex:name "shared" ; ex:back ex:entity . }
				""");
		assertThat(IsoMatcher.isomorphic(input.asDatasetGraph(), snapshot.asDatasetGraph())).isTrue();
	}

	@Test
	void findsVersionLinksInNamedGraphsAndDispatchesThroughTheDatasetInterface() {
		Dataset result = DatasetBridge.transform(materialiser(false), trig("""
				ex:metadata { ex:v1 dct:isVersionOf ex:entity . }
				ex:v1 { ex:v1 ex:name "Alice" . }
				"""));

		assertDataset(result, "ex:entity { ex:entity ex:name \"Alice\" . }");
	}

	@Test
	void restrictedMembersIncludeTheirGraphsAndReferencedBlankGraphsButExcludeContext() {
		Dataset result = materialiser(true).transform(trig("""
				ex:stream tree:member ex:v1 .
				ex:v1 dct:isVersionOf ex:entity ; ex:signature _:signature ; ex:related ex:context .
				ex:context ex:name "context" .
				ex:v1 { ex:arbitrarySubject ex:name "payload" . }
				_:signature { ex:signature ex:value "signed" ; ex:signs ex:v1 . }
				ex:unrelated { ex:context ex:name "unrelated" . }
				"""));

		assertDataset(result, """
				ex:entity ex:signature _:signature ; ex:related ex:context .
				ex:entity { ex:arbitrarySubject ex:name "payload" . }
				_:signature { ex:signature ex:value "signed" ; ex:signs ex:entity . }
				""");
	}

	@Test
	void unrestrictedMaterialisationKeepsUnrelatedContextGraphs() {
		assertDataset(materialiser(false).transform(trig("""
				ex:stream tree:member ex:v1 .
				ex:v1 dct:isVersionOf ex:entity ; ex:name "Alice" .
				ex:context { ex:other ex:name "context" . }
				""")), """
				ex:stream tree:member ex:entity .
				ex:entity ex:name "Alice" .
				ex:context { ex:other ex:name "context" . }
				""");
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void deletesRemoveTheWholeMemberGraphAndItsBlankNodeDescriptions(boolean restrict) {
		VersionMaterialiser materialiser = new VersionMaterialiser(
				ResourceFactory.createProperty("http://purl.org/dc/terms/isVersionOf"), restrict, RDF.type,
				ResourceFactory.createResource("https://www.w3.org/ns/activitystreams#Delete"));
		Dataset result = materialiser.transform(trig("""
				ex:v2 dct:isVersionOf ex:entity .
				ex:v2 { ex:v2 a as:Delete ; ex:signature _:signature .
				        ex:arbitrarySubject ex:name "removed" . }
				_:signature { ex:signature ex:value "removed" . }
				ex:live dct:isVersionOf ex:other .
				ex:live { ex:item ex:name "kept" . }
				"""));

		assertDataset(result, "ex:other { ex:item ex:name \"kept\" . }");
	}

	@Test
	void nestedDeleteMarkersDoNotDeleteAnOrdinaryMembersPayload() {
		VersionMaterialiser materialiser = new VersionMaterialiser(
				ResourceFactory.createProperty("http://purl.org/dc/terms/isVersionOf"), true, RDF.type,
				ResourceFactory.createResource("https://www.w3.org/ns/activitystreams#Delete"));

		assertDataset(materialiser.transform(trig("""
				ex:v1 dct:isVersionOf ex:entity ; ex:audit _:audit .
				ex:v1 { _:audit a as:Delete ; ex:note "historical activity" . }
				""")), """
				ex:entity ex:audit _:audit .
				ex:entity { _:audit a as:Delete ; ex:note "historical activity" . }
				""");
	}

	@Test
	void cyclicBlankNodeDescriptionsTerminateAndRetainTheCycle() {
		assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
				assertDataset(materialiser(true).transform(trig("""
						ex:v1 dct:isVersionOf ex:entity ; ex:detail _:a .
						ex:details { _:a ex:next _:b . _:b ex:next _:a . }
						""")), """
						ex:entity ex:detail _:a .
						ex:details { _:a ex:next _:b . _:b ex:next _:a . }
						"""));
	}

	@Test
	void modelOverloadMatchesDatasetOverloadForTripleInput() {
		Model model = RDFParser.fromString(PREFIXES + """
				ex:stream tree:member ex:v1 .
				ex:v1 dct:isVersionOf ex:entity ; ex:name "Alice" .
				""", Lang.TURTLE).toModel();
		VersionMaterialiser materialiser = materialiser(true);

		assertThat(materialiser.transform(model).isIsomorphicWith(
				materialiser.transform(DatasetBridge.toDataset(model)).getDefaultModel())).isTrue();
		assertThat(materialiser.transform(model).size()).isEqualTo(1);
	}

	@Test
	void invalidVersionIdentifiersInNamedGraphsAreRejected() {
		assertThatThrownBy(() -> materialiser(false).transform(trig(
				"ex:metadata { ex:v1 dct:isVersionOf \"invalid\" . }")))
				.isInstanceOf(ObjectIdentifierException.class);
	}

	private static VersionMaterialiser materialiser(boolean restrict) {
		return new VersionMaterialiser(ResourceFactory.createProperty("http://purl.org/dc/terms/isVersionOf"), restrict);
	}

	private static Dataset trig(String content) {
		return RDFParser.fromString(PREFIXES + content, Lang.TRIG).toDataset();
	}

	private static void assertDataset(Dataset actual, String expected) {
		assertThat(IsoMatcher.isomorphic(actual.asDatasetGraph(), trig(expected).asDatasetGraph())).isTrue();
	}
}
