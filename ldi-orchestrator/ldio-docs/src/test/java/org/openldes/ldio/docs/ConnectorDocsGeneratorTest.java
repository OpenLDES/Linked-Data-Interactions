package org.openldes.ldio.docs;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectorDocsGeneratorTest {
	// Fixtures live outside org.openldes.ldio so they never end up in the real docs or in LDIO's component scan
	private final Map<String, String> files = new ConnectorDocsGenerator("docsfixture").generate();

	@Test
	void generatesAFilePerConnectorAndPerGroup() {
		assertThat(files).containsOnlyKeys(
				"connectors/fixture-acme-out.md",
				"connectors/fixture-plain-in.md",
				"groups/acme-auth.md");
	}

	@Test
	void connectorTableHasOwnPropertiesOnlyAlignedAndEscaped() {
		String expected = "<!-- Generated from the @LdioConnector declaration of Fixture:AcmeOut (docsfixture.AcmeOutConnector). "
				+ "Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->\n"
				+ "\n"
				+ "| Property     | Description                | Required | Default | Example                 | Supported values |\n"
				+ "|:" + "-".repeat(13) + "|:" + "-".repeat(27) + "|:" + "-".repeat(9) + "|:" + "-".repeat(8)
				+ "|:" + "-".repeat(24) + "|:" + "-".repeat(17) + "|\n"
				+ "| _endpoint_   | Target url.                | Yes      | N/A     | http://example.com/acme | Absolute URI     |\n"
				+ "| _mode_       | How to send: one \\| batch. | No       | ONE     |                         | ONE, BATCH       |\n"
				+ "| _batch-size_ | Members per batch.         | No       | 10      | 100                     | Integer          |\n";

		assertThat(files.get("connectors/fixture-acme-out.md")).isEqualTo(expected);
	}

	@Test
	void connectorWithoutPropertiesSaysSo() {
		assertThat(files.get("connectors/fixture-plain-in.md"))
				.endsWith("This component has no configuration properties of its own.\n");
	}

	@Test
	void groupTableHasPrefixedNamesAndCustomSupportedValues() {
		assertThat(files.get("groups/acme-auth.md"))
				.startsWith("<!-- Generated from the @LdioPropertyGroup acme-auth (docsfixture.AcmeAuthGroup).")
				.contains("| _acme-auth.token_ | Access token. | Yes      | N/A     |         | Any [Acme](https://acme.example) token |\n");
	}

	@Test
	void slugs() {
		assertThat(ConnectorDocsGenerator.slug("Ldio:GeoJsonToWktTransformer")).isEqualTo("ldio-geo-json-to-wkt-transformer");
		assertThat(ConnectorDocsGenerator.slug("Ldio:HttpIn")).isEqualTo("ldio-http-in");
		assertThat(ConnectorDocsGenerator.slug("Ldio:RdfAdapter")).isEqualTo("ldio-rdf-adapter");
	}
}
