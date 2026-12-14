package org.openldes.ldio;

import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

@LdioConnector(
		name = LdioGeoJsonToWkt.NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Transforms GeoJSON statements (predicate https://purl.org/geojson/vocab#geometry) to a WKT string.",
		properties = @LdioProperty(name = LdioGeoJsonToWktConnector.TRANSFORM_TO_RDF_WKT, type = PropertyType.BOOLEAN,
				defaultValue = "false", example = "false",
				description = "Transform GeoJson to RDF+WKT format, defaults to false and the default format is WKT"))
public class LdioGeoJsonToWktConnector implements LdioTransformerConfigurator {
	public static final String TRANSFORM_TO_RDF_WKT = "transform-to-rdf+wkt-enabled";

	@Override
	public LdioTransformer configure(ComponentProperties config) {
		boolean transformToRdfWkt = config.getOptionalBoolean(TRANSFORM_TO_RDF_WKT).orElse(false);
		return new LdioGeoJsonToWkt(transformToRdfWkt);
	}
}
