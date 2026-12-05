package org.openldes.ldio;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioVaultTransformer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LdioVersionMaterialiserDatasetTest {
	@Test
	void namedGraphPayloadReachesTheNextTransformer() {
		LdioVersionMaterialiser materialiser = new LdioVersionMaterialiser(
				ResourceFactory.createProperty("http://purl.org/dc/terms/isVersionOf"), true);
		LdioVaultTransformer output = new LdioVaultTransformer();
		LdioTransformer.link(materialiser, List.of(output));
		Dataset member = RDFParser.fromString("""
				<http://ex/v1> <http://purl.org/dc/terms/isVersionOf> <http://ex/entity> .
				<http://ex/v1> { <http://ex/item> <http://ex/title> "payload" . }
				""", Lang.TRIG).toDataset();

		materialiser.applyDataset(member);

		assertThat(output.getDatasets()).hasSize(1);
		Dataset result = output.getDatasets().getFirst();
		assertThat(result.getNamedModel("http://ex/entity").size()).isEqualTo(1);
		assertThat(result.getDefaultModel().isEmpty()).isTrue();
	}
}
