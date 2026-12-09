package org.openldes.ldio.pipeline.web.dto;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The parameter values to create a pipeline from a template with: parameter name to value, as a flat object.
 * <p>
 * A dedicated type rather than a plain <code>Map</code>, which springdoc leaves out of the generated request body.
 */
@Schema(type = "object",
		description = "Parameter values, keyed by parameter name. Required parameters (without a default in the template) must be given; others fall back to their default.",
		additionalPropertiesSchema = String.class,
		example = "{\"key\": \"value\"}")
public class PipelineParametersTO {
	private final Map<String, String> values = new LinkedHashMap<>();

	public PipelineParametersTO() {
	}

	public PipelineParametersTO(Map<String, String> values) {
		if (values != null) {
			this.values.putAll(values);
		}
	}

	@JsonAnySetter
	public void set(String name, String value) {
		values.put(name, value);
	}

	@JsonAnyGetter
	public Map<String, String> getValues() {
		return values;
	}
}
