package org.openldes.ldio.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioConnectorRegistry;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogControllerTest {
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
		beanFactory.registerSingleton("declared", new DeclaredOut());
		beanFactory.registerSingleton("Legacy:Out", (LdioOutputConfigurator) properties -> null);
		mockMvc = MockMvcBuilders.standaloneSetup(new CatalogController(new LdioConnectorRegistry(beanFactory))).build();
	}

	@Test
	void catalogListsNamesByDefault() throws Exception {
		mockMvc.perform(get("/admin/api/v1/catalog"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.outputs", contains("CatalogTest:Out", "Legacy:Out")))
				.andExpect(jsonPath("$.inputs", hasSize(0)));
	}

	@Test
	void expandedCatalogListsFullDeclarations() throws Exception {
		mockMvc.perform(get("/admin/api/v1/catalog").param("expanded", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.outputs[*].name", contains("CatalogTest:Out", "Legacy:Out")))
				.andExpect(jsonPath("$.outputs[1].declared").value(false))
				.andExpect(jsonPath("$.outputs[1].properties", hasSize(0)))
				.andExpect(jsonPath("$.outputs[0].declared").value(true))
				.andExpect(jsonPath("$.outputs[0].description").value("Test output"))
				.andExpect(jsonPath("$.outputs[0].properties[0].name").value("endpoint"))
				.andExpect(jsonPath("$.outputs[0].properties[0].type").value("URI"))
				.andExpect(jsonPath("$.outputs[0].properties[0].required").value(true))
				.andExpect(jsonPath("$.inputs", hasSize(0)));
	}

	@Test
	void expandedFalseListsNames() throws Exception {
		mockMvc.perform(get("/admin/api/v1/catalog").param("expanded", "false"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.outputs", contains("CatalogTest:Out", "Legacy:Out")));
	}

	@Test
	void singleConnectorAndUnknownConnector() throws Exception {
		mockMvc.perform(get("/admin/api/v1/catalog/CatalogTest:Out"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.type").value("OUTPUT"));
		mockMvc.perform(get("/admin/api/v1/catalog/Nope:Nope"))
				.andExpect(status().isNotFound());
	}

	@LdioConnector(name = "CatalogTest:Out", type = ConnectorType.OUTPUT, description = "Test output",
			properties = @LdioProperty(name = "endpoint", type = PropertyType.URI, required = true, description = "Target"))
	static class DeclaredOut implements LdioOutputConfigurator {
		@Override
		public LdiComponent configure(ComponentProperties properties) {
			return null;
		}
	}
}
