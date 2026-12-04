package org.openldes.ldio.pipeline.template;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openldes.ldio.pipeline.OrchestratorConfig;
import org.openldes.ldio.pipeline.persistence.PipelineFileRepository;
import org.openldes.ldio.pipeline.web.dto.ComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.InputComponentDefinitionTO;
import org.openldes.ldio.pipeline.web.dto.PipelineConfigTO;
import org.openldes.ldio.pipeline.web.dto.PipelineTemplateTO;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PipelineTemplatePersistenceTest {
	@TempDir
	Path directory;

	private OrchestratorConfig config() {
		var config = new OrchestratorConfig();
		config.setDirectory(directory.toString());
		return config;
	}

	private static PipelineTemplateTO template() {
		Map<String, String> parameters = new LinkedHashMap<>();
		parameters.put("customer", null);
		parameters.put("ldes-server", "http://ldes-server:8080");
		var input = new InputComponentDefinitionTO("dummyIn", new ComponentDefinitionTO("dummyAdapt", Map.of()),
				Map.of("topics", "members.{{customer}}"));
		var definition = new PipelineConfigTO("members-{{customer}}", "Member versions for {{customer}}", parameters,
				input, List.of(), List.of(new ComponentDefinitionTO("dummyOut", Map.of("endpoint", "{{ldes-server}}/{{customer}}"))));
		return new PipelineTemplateTO("customer-members", definition);
	}

	@Test
	void templatesAreStoredInTemplatesDirectoryAndReloaded() {
		new PipelineTemplateFileRepository(config()).save(template());

		assertThat(directory.resolve("templates").resolve("customer-members.yml")).exists();

		var reloaded = new PipelineTemplateFileRepository(config());
		assertThat(reloaded.get("customer-members")).hasValueSatisfying(template -> {
			assertThat(template.pipeline().name()).isEqualTo("members-{{customer}}");
			assertThat(template.pipeline().parameters())
					.containsEntry("customer", null)
					.containsEntry("ldes-server", "http://ldes-server:8080");
			assertThat(template.pipeline().input().getConfig()).containsEntry("topics", "members.{{customer}}");
		});
	}

	@Test
	void deletedTemplateIsRemovedFromDisk() {
		var repository = new PipelineTemplateFileRepository(config());
		repository.save(template());

		assertThat(repository.delete("customer-members")).isTrue();

		assertThat(directory.resolve("templates").resolve("customer-members.yml")).doesNotExist();
		assertThat(new PipelineTemplateFileRepository(config()).exists("customer-members")).isFalse();
	}

	@Test
	void linkedPipelineIsStoredAsLinkOnly() throws IOException {
		var repository = new PipelineFileRepository(config());
		var link = new PipelineTemplateLink("customer-members", Map.of("customer", "acme"));
		var expanded = new PipelineParameterResolver().resolve(template().pipeline(), link.parameters()).toPipelineConfig();

		repository.activateNewPipeline(expanded, link);

		File file = directory.resolve("members-acme.yml").toFile();
		assertThat(Files.readString(file.toPath()))
				.contains("template")
				.contains("customer-members")
				.contains("acme")
				.doesNotContain("input");
		assertThat(repository.getTemplateLink("members-acme")).contains(link);
		assertThat(repository.getPipelinesLinkedTo("customer-members")).containsExactly("members-acme");
		assertThat(repository.getActivePipeline("members-acme"))
				.hasValueSatisfying(pipeline -> assertThat(pipeline.input().getConfig()).containsEntry("topics", "members.acme"));

		// a restart: the file is read back as a link, not as a plain pipeline
		var restarted = new PipelineFileRepository(config());
		assertThat(restarted.getInactivePipelines()).isEmpty();
		assertThat(restarted.getInactiveLinkedPipelines()).containsExactly(Map.entry(file, link));
	}
}
