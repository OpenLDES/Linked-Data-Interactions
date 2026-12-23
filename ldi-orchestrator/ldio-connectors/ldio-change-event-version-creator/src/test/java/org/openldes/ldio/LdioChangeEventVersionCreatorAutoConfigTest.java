package org.openldes.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldio.config.LdioChangeEventVersionCreatorAutoConfig;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openldes.ldio.LdioChangeEventVersionCreator.NAME;

class LdioChangeEventVersionCreatorAutoConfigTest {

	private static final String EX = "https://example.org/ns#";

	@TempDir
	Path tempDir;

	private final LdioTransformerConfigurator configurator =
			new LdioChangeEventVersionCreatorAutoConfig().ldioChangeEventVersionCreatorConfigurator();

	private static Model event(String name) {
		Model model = ModelFactory.createDefaultModel();
		RDFDataMgr.read(model, LdioChangeEventVersionCreatorAutoConfigTest.class.getResource("/events/" + name).toString());
		return model;
	}

	private LdioTransformer configure(Map<String, String> config, List<Model> received) {
		LdioTransformer transformer = configurator.configure(new ComponentProperties("p", NAME, config));
		LdioTransformer.link(transformer, List.of(new LdioTransformer() {
			@Override
			public void apply(Model model) {
				received.add(model);
			}
		}));
		return transformer;
	}

	private static boolean has(Model model, String attributeClass, String lexical) {
		return model.listStatements(null, ResourceFactory.createProperty(EX + attributeClass), (String) null)
				.toList().stream().anyMatch(s -> s.getObject().isLiteral() && s.getString().equals(lexical));
	}

	private Map<String, String> sqlite(boolean keepState) {
		// SqliteProperties prefixes the directory with "./"
		String directory = Path.of("").toAbsolutePath().relativize(tempDir).toString();
		Map<String, String> config = new HashMap<>();
		config.put("state", "sqlite");
		config.put("keep-state", String.valueOf(keepState));
		config.put("sqlite.directory", directory);
		return config;
	}

	@Test
	void defaults_create_then_update_carries_state_in_memory() {
		List<Model> received = new ArrayList<>();
		var transformer = configure(Map.of(), received);

		transformer.apply(event("create.ttl"));
		transformer.apply(event("update-status.ttl"));

		assertThat(received).hasSize(2);
		assertThat(has(received.get(1), "label", "X")).isTrue();
	}

	@Test
	void keep_state_in_sqlite_survives_a_new_instance() {
		List<Model> first = new ArrayList<>();
		var before = configure(sqlite(true), first);
		before.apply(event("create.ttl"));
		assertThat(first).hasSize(1);
		((LdioChangeEventVersionCreator) before).shutdown();

		List<Model> second = new ArrayList<>();
		var after = configure(sqlite(true), second);
		after.apply(event("update-status.ttl"));

		assertThat(second).hasSize(1);
		assertThat(has(second.get(0), "label", "X")).isTrue();
		((LdioChangeEventVersionCreator) after).shutdown();
	}

	@Test
	void predicate_property_overrides_default() {
		List<Model> received = new ArrayList<>();
		var transformer = configure(Map.of("event-type-predicate", "https://example.org/other#type"), received);

		transformer.apply(event("create.ttl"));

		assertThat(received).isEmpty();
	}

	@Test
	void event_id_in_version_iri_is_off_by_default() {
		List<Model> received = new ArrayList<>();

		configure(Map.of(), received).apply(event("create.ttl"));
		configure(Map.of("event-id-in-version-iri", "true"), received).apply(event("create.ttl"));

		String iri = "https://example.org/id/thing/1/2026-01-01T00:00:00+01:00";
		assertThat(received).hasSize(2);
		assertThat(received.get(0).listSubjects().toList()).contains(ResourceFactory.createResource(iri));
		assertThat(received.get(1).listSubjects().toList()).contains(ResourceFactory.createResource(iri + "/1"));
	}

	@Test
	void kind_pattern_without_capture_group_is_refused() {
		var props = new ComponentProperties("p", NAME, Map.of("kind-pattern", "\\.create\\.v\\d+$"));
		assertThatThrownBy(() -> configurator.configure(props))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("kind-pattern");
	}

	@Test
	void kind_pattern_that_does_not_compile_is_refused() {
		var props = new ComponentProperties("p", NAME, Map.of("kind-pattern", "(unclosed"));
		assertThatThrownBy(() -> configurator.configure(props))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("kind-pattern");
	}

	@Test
	void correction_pattern_that_does_not_compile_is_refused() {
		var props = new ComponentProperties("p", NAME, Map.of("correction-pattern", "(unclosed"));
		assertThatThrownBy(() -> configurator.configure(props))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("correction-pattern");
	}

	@Test
	void state_is_saved_only_after_the_next_component_accepted_the_version() {
		var repository = new org.openldes.ldi.changeevents.InMemoryObjectStateRepository();
		var creator = new LdioChangeEventVersionCreator(new org.openldes.ldi.changeevents.ChangeEventVersionCreator(
				org.openldes.ldi.changeevents.ChangeEventPredicates.defaults(),
				java.util.regex.Pattern.compile("\\.(create|update|delete|transform)\\.v\\d+$"),
				java.util.regex.Pattern.compile("\\.correction\\."), repository), repository);
		List<Model> received = new ArrayList<>();
		boolean[] fail = {true};
		LdioTransformer.link(creator, List.of(new LdioTransformer() {
			@Override
			public void apply(Model model) {
				if (fail[0]) {
					throw new IllegalStateException("delivery failed");
				}
				received.add(model);
			}
		}));

		Model create = event("create.ttl");
		assertThatThrownBy(() -> creator.apply(create)).isInstanceOf(IllegalStateException.class);
		assertThat(repository.get("https://example.org/id/thing/1")).isEmpty();

		fail[0] = false;
		creator.apply(event("create.ttl"));
		assertThat(received).hasSize(1);
		assertThat(repository.get("https://example.org/id/thing/1")).isPresent();
	}
}
