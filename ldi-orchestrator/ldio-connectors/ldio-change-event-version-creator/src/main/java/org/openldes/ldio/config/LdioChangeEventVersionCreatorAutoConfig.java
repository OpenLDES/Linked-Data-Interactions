package org.openldes.ldio.config;

import org.openldes.ldi.changeevents.ChangeEventPredicates;
import org.openldes.ldi.changeevents.ChangeEventVersionCreator;
import org.openldes.ldi.changeevents.ObjectStateRepository;
import org.openldes.ldio.LdioChangeEventVersionCreator;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import static org.openldes.ldio.LdioChangeEventVersionCreator.NAME;

@Configuration
public class LdioChangeEventVersionCreatorAutoConfig {

	@SuppressWarnings("java:S6830")
	@Bean(NAME)
	public LdioTransformerConfigurator ldioChangeEventVersionCreatorConfigurator() {
		return new LdioChangeEventVersionCreatorConfigurator();
	}

	public static class LdioChangeEventVersionCreatorConfigurator implements LdioTransformerConfigurator {
		public static final String KIND_PATTERN = "kind-pattern";
		public static final String CORRECTION_PATTERN = "correction-pattern";
		public static final String EVENT_ID_IN_VERSION_IRI = "event-id-in-version-iri";
		public static final String DEFAULT_KIND_PATTERN = "\\.(create|update|delete|transform)\\.v\\d+$";
		public static final String DEFAULT_CORRECTION_PATTERN = "\\.correction\\.";

		@Override
		public LdioTransformer configure(ComponentProperties properties) {
			final var predicates = predicates(properties);
			final var kindPattern = compile(properties, KIND_PATTERN, DEFAULT_KIND_PATTERN);
			if (kindPattern.matcher("").groupCount() < 1) {
				throw new IllegalArgumentException(("Property '%s' must have at least one capture group, "
						+ "the first one is the kind of the event: %s").formatted(KIND_PATTERN, kindPattern.pattern()));
			}
			final var correctionPattern = compile(properties, CORRECTION_PATTERN, DEFAULT_CORRECTION_PATTERN);
			final boolean eventIdInVersionIri = properties.getOptionalBoolean(EVENT_ID_IN_VERSION_IRI).orElse(false);
			final ObjectStateRepository repository = ObjectStateRepositoryFactory.getRepository(properties);
			return new LdioChangeEventVersionCreator(
					new ChangeEventVersionCreator(predicates, kindPattern, correctionPattern, eventIdInVersionIri, repository),
					repository);
		}

		private static Pattern compile(ComponentProperties properties, String name, String defaultValue) {
			final String value = properties.getOptionalProperty(name).orElse(defaultValue);
			try {
				return Pattern.compile(value);
			} catch (PatternSyntaxException e) {
				throw new IllegalArgumentException("Property '%s' is not a valid regular expression: %s"
						.formatted(name, e.getMessage()), e);
			}
		}

		private static ChangeEventPredicates predicates(ComponentProperties properties) {
			final var d = ChangeEventPredicates.defaults();
			return new ChangeEventPredicates(
					iri(properties, "event-type-predicate", d.eventType()),
					iri(properties, "event-id-predicate", d.eventId()),
					iri(properties, "event-time-predicate", d.eventTime()),
					iri(properties, "object-id-predicate", d.objectId()),
					iri(properties, "object-namespace-predicate", d.objectNamespace()),
					iri(properties, "version-id-predicate", d.versionId()),
					iri(properties, "attributes-predicate", d.attributes()),
					iri(properties, "old-value-predicate", d.oldValue()),
					iri(properties, "new-value-predicate", d.newValue()),
					iri(properties, "impacts-current-state-predicate", d.affectsCurrentState()),
					iri(properties, "correction-category-predicate", d.correctionCategory()),
					iri(properties, "corrects-predicate", d.corrects()),
					iri(properties, "corrected-version-predicate", d.correctedVersion()),
					iri(properties, "corrected-event-predicate", d.correctedEvent()),
					iri(properties, "faulty-value-predicate", d.wrongValue()));
		}

		private static String iri(ComponentProperties properties, String name, String defaultValue) {
			return properties.getOptionalProperty(name).orElse(defaultValue);
		}
	}
}
