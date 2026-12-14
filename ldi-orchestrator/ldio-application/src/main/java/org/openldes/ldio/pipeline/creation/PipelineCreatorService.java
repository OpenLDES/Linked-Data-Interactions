package org.openldes.ldio.pipeline.creation;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.connector.LdioConnectorRegistry;
import org.openldes.ldio.pipeline.OrchestratorConfig;
import org.openldes.ldio.pipeline.PipelineConfig;
import org.openldes.ldio.pipeline.creation.events.InputCreatedEvent;
import org.openldes.ldio.pipeline.creation.model.AdapterDebugger;
import org.openldes.ldio.pipeline.creation.model.ComponentExecutorImpl;
import org.openldes.ldio.pipeline.creation.model.LdiOutputLogger;
import org.openldes.ldio.pipeline.creation.model.LdioSender;
import org.openldes.ldio.pipeline.creation.model.OutputDebugger;
import org.openldes.ldio.pipeline.creation.model.TransformerDebugger;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentDefinition;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.openldes.ldio.pipeline.exception.InvalidPipelineNameException;
import org.openldes.ldio.pipeline.exception.LdiAdapterMissingException;
import org.openldes.ldio.pipeline.exception.PipelineValidationException;
import io.micrometer.observation.ObservationRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.openldes.ldio.pipeline.OrchestratorConfig.DEBUG;
import static org.openldes.ldio.pipeline.OrchestratorConfig.ORCHESTRATOR_NAME;
import static org.openldes.ldio.pipeline.PipelineConfig.NAME_PATTERN;

@Service
public class PipelineCreatorService {
    private static final Logger log = LoggerFactory.getLogger(PipelineCreatorService.class);
    private final Pattern validPipelineNamePattern = Pattern.compile(NAME_PATTERN);
    private final String orchestratorName;
    private final ConfigurableApplicationContext configContext;
    private final ApplicationEventPublisher eventPublisher;
    private final ObservationRegistry observationRegistry;
    private final DefaultListableBeanFactory beanFactory;
    private final LdioConnectorRegistry connectorRegistry;
    private final PipelineConfigValidator validator;

    public PipelineCreatorService(OrchestratorConfig orchestratorConfig, ConfigurableApplicationContext configContext, ApplicationEventPublisher eventPublisher, ObservationRegistry observationRegistry, LdioConnectorRegistry connectorRegistry) {
        this.orchestratorName = orchestratorConfig.getName();
        this.configContext = configContext;
        this.eventPublisher = eventPublisher;
        this.observationRegistry = observationRegistry;
        this.beanFactory = (DefaultListableBeanFactory) configContext.getBeanFactory();
        this.connectorRegistry = connectorRegistry;
        this.validator = new PipelineConfigValidator(connectorRegistry);
    }

    /**
     * Initializes a pipeline with the provided pipeline config
     *
     * @param config Definition of the pipeline
     * @throws InvalidComponentException    when no configurator could be found for the defined component name
     * @throws InvalidPipelineNameException when the pipeline name does not match RegEx {@link PipelineConfig#NAME_PATTERN}
     * @throws PipelineValidationException  when the config does not match the components' {@code @LdioConnector} declarations
     * @throws LdiAdapterMissingException   when a ldi adapter is expected, but not configured
     */
    public void initialisePipeline(PipelineConfig config) {
        String pipeLineName = config.getName();
        validateName(pipeLineName);

        // Resolve placeholders and validate before any component is created, so components only see final values
        resolvePropertyPlaceholders(config);
        validator.validate(config);

        String inputName = config.getInput().getName();
        LdioInputConfigurator configurator = connectorRegistry.configurator(pipeLineName, inputName, LdioInputConfigurator.class);

        LdiAdapter adapter = Optional.ofNullable(config.getInput().getAdapter())
                .map(adapterDefinition -> getLdioAdapter(pipeLineName, adapterDefinition))
                .orElse(null);

        ComponentExecutor executor = componentExecutor(config);

        Map<String, String> inputConfig = new HashMap<>(config.getInput().getConfig().getConfig());
        inputConfig.put(ORCHESTRATOR_NAME, orchestratorName);
        verifyAdapter(config, configurator);

        LdioInput ldiInput = configurator.configure(adapter, executor, eventPublisher, new ComponentProperties(pipeLineName, inputName, inputConfig));

        registerBean(pipeLineName, ldiInput);
        eventPublisher.publishEvent(new InputCreatedEvent(config.getName(), ldiInput));
    }

	private static void verifyAdapter(PipelineConfig config, LdioInputConfigurator configurator) {
		final ComponentDefinition adapter = config.getInput().getAdapter();
		if (configurator.isAdapterRequired() && adapter == null) {
			throw new LdiAdapterMissingException(config.getName(), config.getInput().getName());
		}
		if (!configurator.isAdapterRequired() && adapter != null) {
			log.warn("Pipeline \"{}\": Input: \"{}\": \"{}\" ignored", normalise(config.getName()), normalise(config.getInput().getName()), normalise(adapter.getName()));
		}
	}

    /**
     * Removes the pipeline from the spring bean registry
     *
     * @param pipeline name of the pipeline to delete
     */
    public void removePipeline(String pipeline) {
        LdioInput ldioInput = beanFactory.getBean(pipeline, LdioInput.class);
        ldioInput.shutdown();
        beanFactory.destroyBean(pipeline);
    }

    private ComponentExecutor componentExecutor(final PipelineConfig pipelineConfig) {
        String pipelineName = pipelineConfig.getName();
        List<LdioTransformer> ldioTransformers = pipelineConfig.getTransformers()
                .stream()
                .map(transformer -> getLdioTransformer(pipelineName, transformer))
                .toList();

        List<LdiOutput> ldiOutputs = pipelineConfig.getOutputs()
                .stream()
                .map(componentDefinition -> addPipelineNameIfMissingToComponentDefinition(componentDefinition, pipelineName))
                .map(output -> getLdioOutput(pipelineName, output))
                .toList();

        LdioSender ldioSender = new LdioSender(pipelineConfig.getName(), ldiOutputs);

        List<LdioTransformer> processorChain = new ArrayList<>(ldioTransformers.subList(0, ldioTransformers.size()));

        processorChain.add(ldioSender);

        LdioTransformer ldioTransformerPipeline = processorChain.get(0);

        if (processorChain.size() > 1) {
            ldioTransformerPipeline = LdioTransformer.link(processorChain.get(0), processorChain);
        }

        registerBean(pipelineConfig.getName() + "-ldiSender", ldioSender);

        eventPublisher.publishEvent(new SenderCreatedEvent(pipelineConfig.getName(), ldioSender));

        return new ComponentExecutorImpl(ldioTransformerPipeline);
    }

    private LdiAdapter getLdioAdapter(String pipelineName, ComponentDefinition componentDefinition) {
        boolean debug = componentDefinition.getConfig().getOptionalBoolean(DEBUG).orElse(false);

        LdiAdapter adapter = (LdiAdapter) getLdiComponent(pipelineName, componentDefinition);

        return debug ? new AdapterDebugger(adapter) : adapter;
    }

    private LdioTransformer getLdioTransformer(String pipelineName, ComponentDefinition componentDefinition) {
        boolean debug = componentDefinition.getConfig().getOptionalBoolean(DEBUG).orElse(false);

        LdioTransformer ldiTransformer = connectorRegistry
                .configurator(pipelineName, componentDefinition.getName(), LdioTransformerConfigurator.class)
                .configure(componentDefinition.getConfig());

        return debug ? new TransformerDebugger(ldiTransformer) : ldiTransformer;
    }

    private LdiOutput getLdioOutput(String pipelineName, ComponentDefinition componentDefinition) {
        boolean debug = componentDefinition.getConfig().getOptionalBoolean(DEBUG).orElse(false);

        LdiOutput ldiOutput = (LdiOutput) getLdiComponent(pipelineName, componentDefinition);


        return debug ?
                new LdiOutputLogger(new OutputDebugger(ldiOutput), observationRegistry) :
                new LdiOutputLogger(ldiOutput, observationRegistry);
    }

    private LdiComponent getLdiComponent(String pipelineName, ComponentDefinition componentDefinition) {
        return connectorRegistry
                .configurator(pipelineName, componentDefinition.getName(), LdioConfigurator.class)
                .configure(componentDefinition.getConfig());
    }

    private void registerBean(String pipelineName, Object bean) {
        if (!beanFactory.containsSingleton(pipelineName)) {
            beanFactory.registerSingleton(pipelineName, bean);
        }
    }

    private void validateName(String name) {
        Matcher matcher = validPipelineNamePattern.matcher(name);

        if (!matcher.matches()) {
            throw new InvalidPipelineNameException(name);
        }
    }

    /**
     * When a pipeline is loaded from the spring properties, the pipeline name is missing, which will be added here.
     * This method should be deleted if loading pipelines from the properties is not supported anymore
     */
    private ComponentDefinition addPipelineNameIfMissingToComponentDefinition(ComponentDefinition componentDefinition, String pipelineName) {
        if (componentDefinition.getConfig().getPipelineName() == null) {
            componentDefinition.getConfig().setPipelineName(pipelineName);
        }
        return componentDefinition;
    }

    private static String normalise(String input) {
        return input.replaceAll("[\n\r]", "_");
    }

    private void resolvePropertyPlaceholders(PipelineConfig config) {
        var propertySourcesPlaceholderConfigurer = configContext.getBean(PropertySourcesPlaceholderConfigurer.class);
        var resolver = new PropertySourcesPlaceholdersResolver(propertySourcesPlaceholderConfigurer.getAppliedPropertySources());
        resolvePropertyPlaceHolders(resolver, config.getInput().getConfig());
        if (config.getInput().getAdapter() != null) resolvePropertyPlaceHolders(resolver, config.getInput().getAdapter().getConfig());
        config.getTransformers().forEach(map -> resolvePropertyPlaceHolders(resolver, map.getConfig().getConfig()));
        config.getOutputs().forEach(map -> resolvePropertyPlaceHolders(resolver, map.getConfig().getConfig()));
    }

    private void resolvePropertyPlaceHolders(PropertySourcesPlaceholdersResolver resolver, ComponentProperties componentProperties) {
        if (componentProperties.getConfig() != null) {
            resolvePropertyPlaceHolders(resolver, componentProperties.getConfig());
        }
    }

    private void resolvePropertyPlaceHolders(PropertySourcesPlaceholdersResolver resolver, Map<String, String> map) {
        map.replaceAll((key, value) -> resolver.resolvePlaceholders(value).toString());
    }
}
