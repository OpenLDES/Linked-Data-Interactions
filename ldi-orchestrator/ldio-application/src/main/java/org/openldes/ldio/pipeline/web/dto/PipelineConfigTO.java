package org.openldes.ldio.pipeline.web.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentDefinition;
import org.openldes.ldio.pipeline.creation.valueobjects.InputComponentDefinition;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A pipeline definition.
 *
 * @param parameters optional parameter declarations: parameter name to default value. A parameter without a default
 *                   (<code>null</code> or empty) is required. Parameters are referenced as <code>{{name}}</code>.
 */
public record PipelineConfigTO(String name, String description,
                               @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> parameters,
                               InputComponentDefinitionTO input,
                               List<ComponentDefinitionTO> transformers, List<ComponentDefinitionTO> outputs) {
	@JsonCreator
	public PipelineConfigTO(String name, String description, Map<String, String> parameters, InputComponentDefinitionTO input,
	                        List<ComponentDefinitionTO> transformers, List<ComponentDefinitionTO> outputs) {
		this.name = name;
		this.description = description;
		// LinkedHashMap: keeps declaration order and allows null values (required parameters)
		this.parameters = parameters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parameters);
		this.input = input;
		this.transformers = transformers == null ? List.of() : transformers;
		this.outputs = outputs;
	}

	public PipelineConfigTO(String name, String description, InputComponentDefinitionTO input,
	                        List<ComponentDefinitionTO> transformers, List<ComponentDefinitionTO> outputs) {
		this(name, description, null, input, transformers, outputs);
	}

	/**
	 * Maps a pipeline config to a data transfer object
	 *
	 * @param config the pipeline config to be mapped to a TO
	 * @return the data transfer object
	 */
	public static PipelineConfigTO fromPipelineConfig(PipelineConfig config) {
		var adapter = config.getInput().getAdapter() == null ? null :
				new ComponentDefinitionTO(config.getInput().getAdapter().getName(), config.getInput().getAdapter().getConfigMap());

		var input = new InputComponentDefinitionTO(config.getInput().getName(), adapter, config.getInput().getConfigMap());
		var transformers = config.getTransformers().stream().map(componentDefinition -> new ComponentDefinitionTO(componentDefinition.getName(), componentDefinition.getConfigMap())).toList();
		var outputs = config.getOutputs().stream().map(componentDefinition -> new ComponentDefinitionTO(componentDefinition.getName(), componentDefinition.getConfigMap())).toList();
		return new PipelineConfigTO(config.getName(), config.getDescription(), input, transformers, outputs);
	}

	/**
	 * Maps the instance of the data transfer object to a pipeline config object.
	 * Parameters must have been resolved before, see {@link org.openldes.ldio.pipeline.template.PipelineParameterResolver}.
	 *
	 * @return the pipeline config
	 */
	public PipelineConfig toPipelineConfig() {
		var config = new PipelineConfig();
		config.setName(name);
		config.setDescription(description);
		var adapter = input.getAdapter().map(adapterTO -> new ComponentDefinition(name, adapterTO.name(), adapterTO.config())).orElse(null);
		config.setInput(new InputComponentDefinition(name, input.getName(), input.getConfig(), adapter));
		config.setTransformers(transformers.stream().map(componentDefinitionTO -> componentDefinitionTO.toComponentDefinition(name)).toList());
		config.setOutputs(outputs.stream().map(componentDefinitionTO -> componentDefinitionTO.toComponentDefinition(name)).toList());
		return config;
	}

}
