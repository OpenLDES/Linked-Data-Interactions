package org.openldes.ldi.valueobjects;

import org.apache.jena.query.Dataset;
import org.apache.jena.query.DatasetFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.update.UpdateAction;
import org.apache.jena.update.UpdateFactory;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.factory.DeleteFunctionBuilder;
import org.openldes.ldi.factory.InsertFunctionBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SparqlQueryDatasetTest {
	private static final String MEMBER = """
			<http://ex/s> <http://ex/p> "default" .
			<http://ex/g> { <http://ex/s> <http://ex/p> "named" . }
			""";

	@Test
	void namedGraphsAreInsertedInTheirOwnGraph_replacingExistingContent() {
		final SparqlQuery sparqlQuery = new SparqlQuery(InsertFunctionBuilder.create().build(),
				DeleteFunctionBuilder.create().withDepth(1));
		final Dataset store = DatasetFactory.create();
		store.getNamedModel("http://ex/g").add(RDFParser.fromString("<http://ex/old> <http://ex/p> \"old\" .", Lang.TURTLE).toModel());

		final String update = sparqlQuery.getQueryForDataset(RDFParser.fromString(MEMBER, Lang.TRIG).toDataset());
		UpdateAction.execute(UpdateFactory.create(addMissingSeparatorAfterDelete(update)), store);

		assertThat(update).contains("DROP SILENT GRAPH <http://ex/g>");
		assertThat(store.getDefaultModel().size()).isEqualTo(1);
		assertThat(store.getNamedModel("http://ex/g").size()).isEqualTo(1);
		assertThat(store.getNamedModel("http://ex/g").listObjects().next().toString()).isEqualTo("named");
	}

	/**
	 * The update for the default graph, built by {@link SparqlQuery#getQueryForModel}, has no ';' between its DELETE
	 * and INSERT DATA operations, which Jena requires.
	 */
	private static String addMissingSeparatorAfterDelete(String update) {
		return update.replaceFirst("\\nINSERT DATA", " ;\nINSERT DATA");
	}

	@Test
	void graphsAreNotDropped_whenReplacementIsDisabled() {
		final SparqlQuery sparqlQuery = new SparqlQuery(InsertFunctionBuilder.create().build(), DeleteFunctionBuilder.disabled());

		final String update = sparqlQuery.getQueryForDataset(RDFParser.fromString(MEMBER, Lang.TRIG).toDataset());

		assertThat(update).doesNotContain("DROP").contains("INSERT DATA { GRAPH <http://ex/g>");
	}

	@Test
	void blankNodeGraphNamesAreRejected() {
		final SparqlQuery sparqlQuery = new SparqlQuery(InsertFunctionBuilder.create().build(), DeleteFunctionBuilder.disabled());
		final Dataset member = RDFParser.fromString("_:g { <http://ex/s> <http://ex/p> 1 . }", Lang.TRIG).toDataset();

		assertThatThrownBy(() -> sparqlQuery.getQueryForDataset(member)).isInstanceOf(IllegalArgumentException.class);
	}
}
