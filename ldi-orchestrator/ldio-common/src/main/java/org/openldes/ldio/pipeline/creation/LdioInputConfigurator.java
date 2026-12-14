package org.openldes.ldio.pipeline.creation;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldio.connector.AdapterUsage;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.AnnotationUtils;

/**
 * Interface to manage the configuration of the {@link LdioInput} in LDIO.
 * Implementations are annotated with {@link LdioConnector}; legacy implementations are declared as a bean in a
 * "Ldio[InputName]AutoConfig" class annotated with {@link org.springframework.context.annotation.Configuration}.
 */
public interface LdioInputConfigurator {
	LdioInput configure(LdiAdapter adapter, ComponentExecutor executor, ApplicationEventPublisher eventPublisher, ComponentProperties properties);

	/**
	 * Derived from {@link LdioConnector#adapter()} for annotated configurators. Legacy configurators override it.
	 */
	default boolean isAdapterRequired() {
		LdioConnector connector = AnnotationUtils.findAnnotation(getClass(), LdioConnector.class);
		if (connector == null) {
			throw new IllegalStateException("%s must either be annotated with @LdioConnector or override isAdapterRequired()"
					.formatted(getClass().getName()));
		}
		return connector.adapter() == AdapterUsage.REQUIRED;
	}
}
