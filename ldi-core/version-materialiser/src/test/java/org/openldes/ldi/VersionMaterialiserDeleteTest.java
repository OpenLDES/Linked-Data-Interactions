package org.openldes.ldi;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class VersionMaterialiserDeleteTest {
	private static final Property IS_VERSION_OF = ResourceFactory.createProperty("http://purl.org/dc/terms/isVersionOf");
	private static final Resource AS_DELETE = ResourceFactory.createResource("https://www.w3.org/ns/activitystreams#Delete");

	private static final String DELETE = """
			@prefix dct: <http://purl.org/dc/terms/> .
			@prefix as: <https://www.w3.org/ns/activitystreams#> .
			@prefix tree: <https://w3id.org/tree#> .
			<http://ex/stream> tree:member <http://ex/entity#v2> .
			<http://ex/entity#v2> a as:Delete ;
				dct:isVersionOf <http://ex/entity> ;
				<http://ex/deletedBy> [ <http://ex/name> "someone" ] .
			""";

	private static final String UPDATE = """
			@prefix dct: <http://purl.org/dc/terms/> .
			@prefix as: <https://www.w3.org/ns/activitystreams#> .
			@prefix tree: <https://w3id.org/tree#> .
			<http://ex/stream> tree:member <http://ex/entity#v1> .
			<http://ex/entity#v1> a as:Update ;
				dct:isVersionOf <http://ex/entity> ;
				<http://ex/title> "title" .
			""";

	@Test
	void deleteMaterialisesToAnEmptySetOfTriples_whenRestrictedToMembers() {
		final VersionMaterialiser materialiser = new VersionMaterialiser(IS_VERSION_OF, true, RDF.type, AS_DELETE);

		assertThat(materialiser.transform(turtle(DELETE)).isEmpty()).isTrue();
	}

	@Test
	void deleteKeepsOnlyTheContext_whenNotRestrictedToMembers() {
		final VersionMaterialiser materialiser = new VersionMaterialiser(IS_VERSION_OF, false, RDF.type, AS_DELETE);

		final Model result = materialiser.transform(turtle(DELETE));

		assertThat(result.isIsomorphicWith(turtle("""
				<http://ex/stream> <https://w3id.org/tree#member> <http://ex/entity> .
				"""))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void otherVersionsMaterialiseAsBefore(boolean restrictToMembers) {
		final Model withDeletes = new VersionMaterialiser(IS_VERSION_OF, restrictToMembers, RDF.type, AS_DELETE)
				.transform(turtle(UPDATE));
		final Model withoutDeletes = new VersionMaterialiser(IS_VERSION_OF, restrictToMembers)
				.transform(turtle(UPDATE));

		assertThat(withDeletes.isIsomorphicWith(withoutDeletes)).isTrue();
		assertThat(withDeletes.contains(ResourceFactory.createResource("http://ex/entity"),
				ResourceFactory.createProperty("http://ex/title"))).isTrue();
	}

	@Test
	void deleteIsMaterialisedAsAState_whenNoDeleteMarkerIsConfigured() {
		final Model result = new VersionMaterialiser(IS_VERSION_OF, true).transform(turtle(DELETE));

		assertThat(result.contains(ResourceFactory.createResource("http://ex/entity"), RDF.type, AS_DELETE)).isTrue();
	}

	@Test
	void onlyTheDeletedVersionIsLeftOut_whenAModelHoldsSeveralVersions() {
		final VersionMaterialiser materialiser = new VersionMaterialiser(IS_VERSION_OF, true, RDF.type, AS_DELETE);
		final Model input = turtle(DELETE).add(turtle(UPDATE.replace("http://ex/entity", "http://ex/other")));

		final Model result = materialiser.transform(input);

		assertThat(result.listSubjects().toSet()).containsExactly(ResourceFactory.createResource("http://ex/other"));
	}

	private static Model turtle(String content) {
		return RDFParser.fromString(content, Lang.TURTLE).toModel();
	}
}
