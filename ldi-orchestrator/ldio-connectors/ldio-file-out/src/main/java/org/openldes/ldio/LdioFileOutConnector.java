package org.openldes.ldio;

import org.apache.jena.rdf.model.ResourceFactory;
import org.openldes.ldi.timestampextractor.TimestampExtractor;
import org.openldes.ldi.timestampextractor.TimestampFromCurrentTimeExtractor;
import org.openldes.ldi.timestampextractor.TimestampFromPathExtractor;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import java.io.File;

import static org.openldes.ldio.LdioFileOut.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Writes every model as a Turtle file to an archive directory, in a {yyyy}/{MM}/{dd} folder structure based on the model's timestamp.",
		properties = {
				@LdioProperty(name = LdioFileOutConnector.ARCHIVE_ROOT_DIR_PROP, required = true,
						description = "Root directory of the archive",
						example = "/ldio/archive"),
				@LdioProperty(name = LdioFileOutConnector.TIMESTAMP_PATH_PROP,
						description = "Property whose value is used as the timestamp of the model. Without it, the current time is used",
						example = "http://www.w3.org/ns/prov#generatedAtTime",
						supportedValues = "URI of an RDF property")
		})
public class LdioFileOutConnector implements LdioOutputConfigurator {
	public static final String ARCHIVE_ROOT_DIR_PROP = "archive-root-dir";
	public static final String TIMESTAMP_PATH_PROP = "timestamp-path";

	@Override
	public LdiComponent configure(ComponentProperties properties) {
		final String archiveDirectory = properties.getProperty(ARCHIVE_ROOT_DIR_PROP);
		final TimestampExtractor timestampExtractor = properties.getOptionalProperty(TIMESTAMP_PATH_PROP)
				.map(ResourceFactory::createProperty)
				.map(TimestampFromPathExtractor::new)
				.map(TimestampExtractor.class::cast)
				.orElseGet(TimestampFromCurrentTimeExtractor::new);

		return new LdioFileOut(timestampExtractor, removeTrailingSlash(archiveDirectory));
	}

	private String removeTrailingSlash(String path) {
		int indexLastChar = path.length() - 1;
		String substring = path.substring(indexLastChar);
		if (File.separator.equals(substring)) {
			return path.substring(0, indexLastChar);
		} else {
			return path;
		}
	}
}
