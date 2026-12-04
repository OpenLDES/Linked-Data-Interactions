package org.openldes.ldio.pipeline.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = {PipelineController.class})
@AutoConfigureMockMvc
@ComponentScan({
		"org.openldes.ldio",
		"org.openldes.ldio.config",
		"org.openldes.ldio.repositories",
		"org.openldes.ldio.services"
})
@ActiveProfiles("rest")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PipelineTemplateControllerTest {
	private static final String TEMPLATES = "/admin/api/v1/pipeline-template";
	private static final String PIPELINES = "/admin/api/v1/pipeline";
	private static final String TEMPLATE = """
			template: customer-members
			pipeline:
			  name: "members-{{customer}}"
			  description: "Member versions for {{customer}}"
			  parameters:
			    customer:
			    ldes-server: "http://ldes-server:8080"
			  input:
			    name: dummyIn
			    config:
			      topics: "members.{{customer}}"
			    adapter:
			      name: dummyAdapt
			  transformers:
			    - name: dummyTransform
			  outputs:
			    - name: dummyOut
			      config:
			        endpoint: "{{ldes-server}}/{{customer}}-members"
			""";

	@Autowired
	private MockMvc mockMvc;

	private void storeTemplate() throws Exception {
		mockMvc.perform(post(TEMPLATES).contentType("application/yaml").content(TEMPLATE).accept("application/json"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.template").value("customer-members"));
	}

	private void createPipeline(String body) throws Exception {
		mockMvc.perform(post(TEMPLATES + "/customer-members").contentType("application/yaml").content(body).accept("application/json"))
				.andExpect(status().isCreated());
	}

	@Test
	void templateLifecycle() throws Exception {
		storeTemplate();
		mockMvc.perform(get(TEMPLATES).accept("application/json"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].pipeline.parameters.ldes-server").value("http://ldes-server:8080"));

		mockMvc.perform(post(TEMPLATES + "/customer-members").contentType("application/yaml").content("customer: acme").accept("application/json"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("members-acme"))
				.andExpect(jsonPath("$.template").value("customer-members"))
				.andExpect(jsonPath("$.parameters.customer").value("acme"))
				.andExpect(jsonPath("$.outputs[0].config.endpoint").value("http://ldes-server:8080/acme-members"));
		createPipeline("""
				customer: globex
				ldes-server: "http://ldes-server-eu:8080"
				""");

		// flat list: expanded, with template and parameters
		mockMvc.perform(get(PIPELINES).accept("application/json"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.name == 'members-globex')].outputs[0].config.endpoint").value("http://ldes-server-eu:8080/globex-members"))
				.andExpect(jsonPath("$[?(@.name == 'valid-pipeline')].template").isEmpty());

		// grouped view
		mockMvc.perform(get(PIPELINES).param("view", "by-template").accept("application/json"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].template").value("customer-members"))
				.andExpect(jsonPath("$[0].pipeline.name").value("members-{{customer}}"))
				.andExpect(jsonPath("$[0].instances", hasSize(2)))
				.andExpect(jsonPath("$[0].instances[0].name").value("members-acme"))
				.andExpect(jsonPath("$[1].name").value("valid-pipeline"));
		mockMvc.perform(get(PIPELINES).param("view", "by-templat"))
				.andExpect(status().isBadRequest());

		// one pipeline
		mockMvc.perform(get(PIPELINES + "/members-acme").accept("application/json"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.template").value("customer-members"))
				.andExpect(jsonPath("$.parameters.customer").value("acme"))
				.andExpect(jsonPath("$.pipeline.input.config.topics").value("members.{{customer}}"));
		mockMvc.perform(get(PIPELINES + "/valid-pipeline").accept("application/json"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("valid-pipeline"))
				.andExpect(jsonPath("$.input.name").value("dummyIn"));
		mockMvc.perform(get(PIPELINES + "/unknown").accept("application/json"))
				.andExpect(status().isNotFound());

		// a template with linked pipelines can't be deleted
		mockMvc.perform(delete(TEMPLATES + "/customer-members"))
				.andExpect(status().isConflict())
				.andExpect(content().string(containsString("members-acme, members-globex")));

		mockMvc.perform(delete(PIPELINES + "/members-acme")).andExpect(status().isAccepted());
		mockMvc.perform(delete(PIPELINES + "/members-globex")).andExpect(status().isAccepted());
		mockMvc.perform(delete(TEMPLATES + "/customer-members")).andExpect(status().isNoContent());
		mockMvc.perform(delete(TEMPLATES + "/customer-members")).andExpect(status().isNotFound());
	}

	@Test
	void storingTemplateTwiceIsConflict() throws Exception {
		storeTemplate();
		mockMvc.perform(post(TEMPLATES).contentType("application/yaml").content(TEMPLATE))
				.andExpect(status().isConflict());
	}

	@Test
	void templateWithUndeclaredParameterIsRejected() throws Exception {
		mockMvc.perform(post(TEMPLATES).contentType("application/yaml").content(TEMPLATE.replace("ldes-server: \"http", "other: \"http")))
				.andExpect(status().isBadRequest())
				.andExpect(content().string(containsString("\"ldes-server\" is used but not declared")));
	}

	@Test
	void templateWithUnknownComponentIsRejected() throws Exception {
		mockMvc.perform(post(TEMPLATES).contentType("application/yaml").content(TEMPLATE.replace("name: dummyOut", "name: noSuchOut")))
				.andExpect(status().isBadRequest())
				.andExpect(content().string(containsString("noSuchOut")));
	}

	@Test
	void creatingFromUnknownTemplateIsNotFound() throws Exception {
		mockMvc.perform(post(TEMPLATES + "/unknown").contentType("application/yaml").content("customer: acme"))
				.andExpect(status().isNotFound());
	}

	@Test
	void missingAndUnknownParametersAreRejected() throws Exception {
		storeTemplate();
		mockMvc.perform(post(TEMPLATES + "/customer-members").contentType("application/yaml").content("custmer: acme"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string(containsString("unknown parameter \"custmer\"")))
				.andExpect(content().string(containsString("missing value for required parameter \"customer\"")));
	}

	@Test
	void resultingPipelineNameMustBeValid() throws Exception {
		storeTemplate();
		mockMvc.perform(post(TEMPLATES + "/customer-members").contentType("application/yaml").content("customer: a/b"))
				.andExpect(status().isBadRequest())
				.andExpect(content().string(containsString("Invalid pipeline name")));
	}

	@Test
	void creatingSamePipelineTwiceIsConflict() throws Exception {
		storeTemplate();
		createPipeline("customer: acme");
		mockMvc.perform(post(TEMPLATES + "/customer-members").contentType("application/yaml").content("customer: acme"))
				.andExpect(status().isConflict());
	}

	@Test
	void plainPipelineWithParametersUsesDefaults() throws Exception {
		mockMvc.perform(post(PIPELINES).contentType("application/yaml").accept("application/json").content("""
						name: "plain-{{suffix}}"
						parameters:
						  suffix: one
						input:
						  name: dummyIn
						  adapter:
						    name: dummyAdapt
						outputs:
						  - name: dummyOut
						    config:
						      endpoint: "http://{{suffix}}"
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("plain-one"))
				.andExpect(jsonPath("$.outputs[0].config.endpoint").value("http://one"));
	}
}
