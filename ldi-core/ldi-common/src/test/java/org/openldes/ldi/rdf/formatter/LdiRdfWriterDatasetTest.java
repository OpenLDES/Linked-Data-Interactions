package org.openldes.ldi.rdf.formatter;

import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openldes.ldi.types.DatasetBridge;

import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LdiRdfWriterDatasetTest {
	private static final String TRIG = """
			<http://ex/s> <http://ex/p> "default" .
			<http://ex/g> { <http://ex/s> <http://ex/p> "named" . }
			""";

	private static Dataset dataset() {
		return RDFParser.fromString(TRIG, Lang.TRIG).toDataset();
	}

	private static LdiRdfWriter writer(String contentType) {
		return LdiRdfWriter.getRdfWriter(new LdiRdfWriterProperties(Map.of(LdiRdfWriterProperties.CONTENT_TYPE, contentType)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"application/trig", "application/n-quads", "application/ld+json"})
	void quadFormatsWriteNamedGraphs(String contentType) {
		final String written = writer(contentType).writeDataset(dataset());

		final Dataset readBack = RDFParser.fromString(written, Lang.TRIG.getHeaderString().equals(contentType) ? Lang.TRIG
				: "application/n-quads".equals(contentType) ? Lang.NQUADS : Lang.JSONLD).toDataset();
		assertThat(readBack.getDefaultModel().size()).isEqualTo(1);
		assertThat(readBack.getNamedModel("http://ex/g").size()).isEqualTo(1);
	}

	@Test
	void tripleFormatWritesDefaultGraphOnly() {
		final ByteArrayOutputStream output = new ByteArrayOutputStream();
		writer("text/turtle").writeDatasetToOutputStream(dataset(), output);

		assertThat(output.toString()).contains("default").doesNotContain("named");
	}

	@Test
	void datasetWithoutNamedGraphsIsWrittenExactlyLikeItsModel() {
		final var model = RDFParser.fromString("<http://ex/s> <http://ex/p> \"x\" .", Lang.TURTLE).toModel();
		final LdiRdfWriter writer = writer("application/trig");

		assertThat(writer.writeDataset(DatasetBridge.toDataset(model))).isEqualTo(writer.write(model));
	}
}
