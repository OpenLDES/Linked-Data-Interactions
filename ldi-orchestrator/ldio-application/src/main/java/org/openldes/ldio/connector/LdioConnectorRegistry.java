package org.openldes.ldio.connector;

import org.openldes.ldio.pipeline.creation.LdioConfigurator;
import org.openldes.ldio.pipeline.creation.LdioInputConfigurator;
import org.openldes.ldio.pipeline.exception.InvalidComponentException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.security.CodeSource;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * All connectors LDIO can use in a pipeline, by the name used in pipeline definitions.
 * <p>
 * Built from beans annotated with {@link LdioConnector}, plus (deprecated) configurator beans without the annotation,
 * which are registered under their bean name. Built when all singletons are instantiated, so inconsistent declarations
 * and duplicate names stop LDIO at startup.
 */
@Component
public class LdioConnectorRegistry implements SmartInitializingSingleton {
	private static final Logger log = LoggerFactory.getLogger(LdioConnectorRegistry.class);

	private final ListableBeanFactory beanFactory;
	private volatile Map<String, RegisteredConnector> connectors;

	public LdioConnectorRegistry(ListableBeanFactory beanFactory) {
		this.beanFactory = beanFactory;
	}

	public record RegisteredConnector(ConnectorDescriptor descriptor, Object configurator) {
	}

	@Override
	public void afterSingletonsInstantiated() {
		connectors();
	}

	public Optional<RegisteredConnector> find(String name) {
		return Optional.ofNullable(connectors().get(name));
	}

	/**
	 * @throws InvalidComponentException when no connector has this name, or it is not of the expected kind
	 */
	public <T> T configurator(String pipelineName, String name, Class<T> configuratorType) {
		return find(name)
				.map(RegisteredConnector::configurator)
				.filter(configuratorType::isInstance)
				.map(configuratorType::cast)
				.orElseThrow(() -> new InvalidComponentException(pipelineName, name));
	}

	public Set<String> names(ConnectorType type) {
		return connectors().values().stream()
				.map(RegisteredConnector::descriptor)
				.filter(descriptor -> descriptor.type() == type)
				.map(ConnectorDescriptor::name)
				.collect(Collectors.toCollection(TreeSet::new));
	}

	/**
	 * @return the descriptors of all connectors of this type, sorted by name
	 */
	public List<ConnectorDescriptor> descriptors(ConnectorType type) {
		return connectors().values().stream()
				.map(RegisteredConnector::descriptor)
				.filter(descriptor -> descriptor.type() == type)
				.sorted(Comparator.comparing(ConnectorDescriptor::name))
				.toList();
	}

	public Collection<ConnectorDescriptor> descriptors() {
		return connectors().values().stream().map(RegisteredConnector::descriptor).toList();
	}

	private Map<String, RegisteredConnector> connectors() {
		Map<String, RegisteredConnector> result = connectors;
		if (result == null) {
			synchronized (this) {
				result = connectors;
				if (result == null) {
					result = build();
					connectors = result;
				}
			}
		}
		return result;
	}

	private Map<String, RegisteredConnector> build() {
		Map<String, RegisteredConnector> result = new LinkedHashMap<>();

		beanFactory.getBeansWithAnnotation(LdioConnector.class).values().forEach(bean -> {
			Class<?> beanClass = AopUtils.getTargetClass(bean);
			register(result, new RegisteredConnector(ConnectorDescriptor.of(beanClass, origin(beanClass)), bean));
		});

		Map<String, Object> legacyBeans = new LinkedHashMap<>(beanFactory.getBeansOfType(LdioInputConfigurator.class));
		legacyBeans.putAll(beanFactory.getBeansOfType(LdioConfigurator.class));
		legacyBeans.forEach((beanName, bean) -> {
			Class<?> beanClass = AopUtils.getTargetClass(bean);
			if (AnnotationUtils.findAnnotation(beanClass, LdioConnector.class) == null) {
				ConnectorType type = ConnectorType.ofConfiguratorClass(beanClass).orElse(null);
				register(result, new RegisteredConnector(ConnectorDescriptor.legacy(beanName, type, origin(beanClass)), bean));
			}
		});

		long declared = result.values().stream().filter(connector -> connector.descriptor().declared()).count();
		log.info("Registered {} LDIO connectors: {} declared with @LdioConnector, {} legacy @Bean configurators",
				result.size(), declared, result.size() - declared);
		return Map.copyOf(result);
	}

	private static void register(Map<String, RegisteredConnector> connectors, RegisteredConnector connector) {
		String name = connector.descriptor().name();
		RegisteredConnector existing = connectors.putIfAbsent(name, connector);
		if (existing != null) {
			throw new InvalidConnectorDeclarationException("Two LDIO connectors are named \"%s\": %s (%s) and %s (%s)"
					.formatted(name,
							existing.configurator().getClass().getName(), existing.descriptor().origin(),
							connector.configurator().getClass().getName(), connector.descriptor().origin()));
		}
	}

	/**
	 * @return the file name of the jar the class was loaded from, e.g. {@code ldio-http-out-jar-with-dependencies.jar},
	 * or null when unknown
	 */
	static String origin(Class<?> type) {
		CodeSource codeSource = type.getProtectionDomain().getCodeSource();
		URL location = codeSource == null ? null : codeSource.getLocation();
		if (location == null) {
			return null;
		}
		String path = location.toString();
		int jarEnd = path.indexOf(".jar");
		if (jarEnd >= 0) {
			path = path.substring(0, jarEnd + ".jar".length());
		} else if (path.endsWith("/")) {
			path = path.substring(0, path.length() - 1);
		}
		return path.substring(path.lastIndexOf('/') + 1);
	}
}
