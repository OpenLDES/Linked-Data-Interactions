package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.groups.RdfWriterPropertyGroup;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldi.rdf.formatter.LdiRdfWriterProperties.RDF_WRITER;

@LdioConnector(
		name = LdiConsoleOut.NAME,
		type = ConnectorType.OUTPUT,
		description = "Writes the model to the console (the LDIO log).",
		propertyGroups = RdfWriterPropertyGroup.class)
public class LdioConsoleOutConnector implements LdioOutputConfigurator {

	@Override
	public LdiComponent configure(ComponentProperties config) {
		LdiRdfWriterProperties writerProperties = new LdiRdfWriterProperties(
				config.extractNestedProperties(RDF_WRITER).getConfig());

		return new LdiConsoleOut(writerProperties);
	}
}
