package com.example.ldio;

import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the connectors of this jar with LDIO.
 * <p>
 * Each bean is a configurator whose bean name is the component name used in a pipeline definition.
 * The class is listed in
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports},
 * so LDIO picks it up from any package: no need to live under {@code org.openldes.ldio}.
 */
@Configuration
public class ExampleConnectorAutoConfig {

	@Bean(TagTransformer.NAME)
	public LdioTransformerConfigurator tagTransformer() {
		return properties -> new TagTransformer(properties.getProperty("tag"));
	}

	@Bean(TripleCountOut.NAME)
	public LdioOutputConfigurator tripleCountOut() {
		return properties -> new TripleCountOut(properties.getOptionalProperty("label").orElse("default"));
	}
}
