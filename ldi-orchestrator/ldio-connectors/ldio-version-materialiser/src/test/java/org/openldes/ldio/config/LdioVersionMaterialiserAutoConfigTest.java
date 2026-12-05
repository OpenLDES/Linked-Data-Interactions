package org.openldes.ldio.config;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LdioVersionMaterialiserAutoConfigTest {
	private static final String DELETE = """
			<http://ex/entity#v2> a <https://www.w3.org/ns/activitystreams#Delete> ;
				<http://purl.org/dc/terms/isVersionOf> <http://ex/entity> .
			""";

	private final List<Model> received = new ArrayList<>();

	@Test
	void deleteMaterialisesToAnEmptyModel_whenDeleteObjectIsConfigured() {
		final LdioTransformer materialiser = configure(Map.of(
				"versionDelete-object", "https://www.w3.org/ns/activitystreams#Delete"));

		materialiser.apply(RDFParser.fromString(DELETE, Lang.TURTLE).toModel());

		assertThat(received).hasSize(1);
		assertThat(received.getFirst().isEmpty()).isTrue();
	}

	@Test
	void deleteMaterialisesToAState_byDefault() {
		final LdioTransformer materialiser = configure(Map.of());

		materialiser.apply(RDFParser.fromString(DELETE, Lang.TURTLE).toModel());

		assertThat(received).hasSize(1);
		assertThat(received.getFirst().size()).isEqualTo(1);
	}

	private LdioTransformer configure(Map<String, String> config) {
		final LdioTransformer materialiser = new LdioVersionMaterialiserAutoConfig().ldioConfigurator()
				.configure(new ComponentProperties("pipeline", "Ldio:VersionMaterialiser", config));
		return LdioTransformer.link(materialiser, List.of(new LdioTransformer() {
			@Override
			public void apply(Model model) {
				received.add(model);
			}
		}));
	}
}
