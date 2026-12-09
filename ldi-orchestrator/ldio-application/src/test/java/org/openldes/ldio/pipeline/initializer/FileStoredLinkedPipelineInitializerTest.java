package org.openldes.ldio.pipeline.initializer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.openldes.ldio.pipeline.OrchestratorConfig;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.PipelineServiceImpl;
import org.openldes.ldio.pipeline.persistence.PipelineFileRepository;
import org.openldes.ldio.pipeline.template.PipelineParameterResolver;
import org.openldes.ldio.pipeline.template.PipelineTemplateFileRepository;
import org.openldes.ldio.pipeline.template.PipelineTemplateLink;
import org.openldes.ldio.pipeline.template.PipelineTemplateService;
import org.springframework.context.ApplicationContext;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * At startup, a pipeline stored as a link to its template is expanded from that template.
 */
class FileStoredLinkedPipelineInitializerTest {
	@TempDir
	Path directory;

	@Test
	void linkedPipelinesAreExpandedFromTheirTemplate() throws IOException {
		Files.createDirectories(directory.resolve("templates"));
		Files.writeString(directory.resolve("templates/customer-members.yml"), """
				template: customer-members
				pipeline:
				  name: "members-{{customer}}"
				  parameters:
				    customer:
				  input:
				    name: dummyIn
				    config:
				      topics: "members.{{customer}}"
				  outputs:
				    - name: dummyOut
				""");
		Files.writeString(directory.resolve("members-acme.yml"), """
				template: customer-members
				parameters:
				  customer: acme
				""");
		Files.writeString(directory.resolve("orphan.yml"), """
				template: removed-template
				parameters:
				  customer: acme
				""");

		var config = new OrchestratorConfig();
		config.setDirectory(directory.toString());
		var pipelineRepository = new PipelineFileRepository(config);
		var pipelineService = mock(PipelineServiceImpl.class);
		when(pipelineService.addPipeline(any(PipelineConfig.class), any(File.class), any(PipelineTemplateLink.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		var resolver = new PipelineParameterResolver();
		var templateService = new PipelineTemplateService(new PipelineTemplateFileRepository(config), pipelineRepository,
				pipelineService, resolver, mock(ApplicationContext.class));

		var initialised = new FileStoredPipelineInitializer(pipelineService, pipelineRepository, templateService, resolver)
				.initPipelines();

		// the orphan is logged and skipped
		assertThat(initialised).extracting(PipelineConfig::getName).containsExactly("members-acme");
		var captor = ArgumentCaptor.forClass(PipelineConfig.class);
		verify(pipelineService).addPipeline(captor.capture(), eq(directory.resolve("members-acme.yml").toFile()),
				eq(new PipelineTemplateLink("customer-members", Map.of("customer", "acme"))));
		assertThat(captor.getValue().getInput().getConfigMap()).containsEntry("topics", "members.acme");
	}
}
