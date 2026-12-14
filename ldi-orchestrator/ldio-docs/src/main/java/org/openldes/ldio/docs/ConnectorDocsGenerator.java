package org.openldes.ldio.docs;

import org.openldes.ldio.connector.ConnectorDescriptor;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;
import org.openldes.ldio.connector.PropertyDescriptor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Generates Markdown property tables from {@link LdioConnector} declarations, to be included in the docs:
 * <ul>
 *     <li>{@code connectors/<connector>.md}: the connector's own properties, e.g. {@code connectors/ldio-rdf-adapter.md}
 *     for {@code Ldio:RdfAdapter}</li>
 *     <li>{@code groups/<id>.md}: the properties of a shared {@link LdioPropertyGroup}, e.g. {@code groups/rdf-writer.md}</li>
 * </ul>
 * Paths are relative to {@link #OUTPUT_DIRECTORY}, which is relative to the docs root. Pages include them with e.g.
 * {@code {% include ldio-generated/connectors/ldio-rdf-adapter.md %}}.
 */
public class ConnectorDocsGenerator {
	public static final String OUTPUT_DIRECTORY = "_includes/ldio-generated";
	static final String REGENERATE_COMMAND = "mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs";
	private static final String[] HEADERS = {"Property", "Description", "Required", "Default", "Example", "Supported values"};

	private final String basePackage;

	/**
	 * @param basePackage package scanned for classes annotated with {@link LdioConnector}, e.g. {@code org.openldes.ldio}
	 */
	public ConnectorDocsGenerator(String basePackage) {
		this.basePackage = basePackage;
	}

	/**
	 * @return file contents by path relative to {@link #OUTPUT_DIRECTORY}, sorted by path
	 */
	public SortedMap<String, String> generate() {
		SortedMap<String, String> files = new TreeMap<>();
		Map<String, Class<?>> groups = new TreeMap<>();

		for (Class<?> connectorClass : connectorClasses()) {
			ConnectorDescriptor descriptor = ConnectorDescriptor.of(connectorClass, null);
			put(files, "connectors/" + slug(descriptor.name()) + ".md", connectorFile(descriptor, connectorClass));

			for (Class<?> groupClass : connectorClass.getAnnotation(LdioConnector.class).propertyGroups()) {
				LdioPropertyGroup group = groupClass.getAnnotation(LdioPropertyGroup.class);
				Class<?> existing = groups.putIfAbsent(group.id(), groupClass);
				if (existing != null && existing != groupClass) {
					throw new IllegalStateException("Property group id \"%s\" is used by both %s and %s"
							.formatted(group.id(), existing.getName(), groupClass.getName()));
				}
			}
		}
		groups.forEach((id, groupClass) -> put(files, "groups/" + id + ".md", groupFile(groupClass)));
		return files;
	}

	private List<Class<?>> connectorClasses() {
		var scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(LdioConnector.class));
		return scanner.findCandidateComponents(basePackage).stream()
				.map(BeanDefinition::getBeanClassName)
				.sorted()
				.<Class<?>>map(className -> ClassUtils.resolveClassName(className, getClass().getClassLoader()))
				.toList();
	}

	private static String connectorFile(ConnectorDescriptor descriptor, Class<?> connectorClass) {
		String header = header("the @LdioConnector declaration of %s (%s)"
				.formatted(descriptor.name(), connectorClass.getName()));
		List<PropertyDescriptor> ownProperties = descriptor.properties().stream()
				.filter(property -> property.group() == null)
				.toList();
		if (ownProperties.isEmpty()) {
			return header + "This component has no configuration properties of its own.\n";
		}
		return header + table(ownProperties);
	}

	private static String groupFile(Class<?> groupClass) {
		LdioPropertyGroup group = groupClass.getAnnotation(LdioPropertyGroup.class);
		List<PropertyDescriptor> properties = Arrays.stream(group.properties())
				.map((LdioProperty property) -> PropertyDescriptor.of(property, group))
				.toList();
		return header("the @LdioPropertyGroup %s (%s)".formatted(group.id(), groupClass.getName())) + table(properties);
	}

	private static String header(String source) {
		return "<!-- Generated from %s. Do not edit: change the annotation and run %s -->\n\n"
				.formatted(source, REGENERATE_COMMAND);
	}

	private static String table(Collection<PropertyDescriptor> properties) {
		MarkdownTable table = new MarkdownTable(HEADERS);
		properties.forEach(property -> table.row(
				"_" + property.name() + "_",
				property.description(),
				property.required() ? "Yes" : "No",
				property.hasDefault() ? property.defaultValue() : "N/A",
				property.example(),
				supportedValues(property)));
		return table.render();
	}

	static String supportedValues(PropertyDescriptor property) {
		if (property.supportedValues() != null) {
			return property.supportedValues();
		}
		return switch (property.type()) {
			case ENUM -> String.join(", ", property.allowedValues());
			case BOOLEAN -> "true or false";
			case INTEGER -> "Integer";
			case DURATION -> "ISO 8601 Duration";
			case URI -> "Absolute URI";
			case LIST -> "List";
			case STRING -> "String";
		};
	}

	/**
	 * {@code Ldio:GeoJsonToWktTransformer} becomes {@code ldio-geo-json-to-wkt-transformer}.
	 */
	static String slug(String connectorName) {
		return connectorName
				.replaceAll("([a-z0-9])([A-Z])", "$1-$2")
				.replaceAll("[^A-Za-z0-9]+", "-")
				.toLowerCase();
	}

	private static void put(Map<String, String> files, String path, String content) {
		if (files.putIfAbsent(path, content) != null) {
			throw new IllegalStateException("Two connectors generate the same docs file " + path);
		}
	}
}
