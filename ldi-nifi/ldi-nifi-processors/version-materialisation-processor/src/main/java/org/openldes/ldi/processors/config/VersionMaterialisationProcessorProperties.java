package org.openldes.ldi.processors.config;

import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.processor.ProcessContext;
import org.apache.nifi.processor.util.StandardValidators;

import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;

public class VersionMaterialisationProcessorProperties {

	private VersionMaterialisationProcessorProperties() {
	}

	public static final PropertyDescriptor RESTRICT_TO_MEMBERS = new PropertyDescriptor.Builder()
			.name("RESTRICT_TO_MEMBERS")
			.displayName("Restrict output to members")
			.description("When enabled, only the member and the blank nodes references are included.")
			.required(false)
			.defaultValue(FALSE.toString())
			.allowableValues(FALSE.toString(), TRUE.toString())
			.addValidator(StandardValidators.BOOLEAN_VALIDATOR)
			.build();

	public static final PropertyDescriptor VERSION_OF_PROPERTY = new PropertyDescriptor.Builder()
			.name("VERSION_OF_PROPERTY")
			.displayName("Version of property")
			.description("Property that points to the versionOfPath")
			.required(true)
			.defaultValue("http://purl.org/dc/terms/isVersionOf")
			.addValidator(StandardValidators.NON_EMPTY_VALIDATOR)
			.addValidator(StandardValidators.URI_VALIDATOR)
			.build();

	public static final PropertyDescriptor VERSION_DELETE_PROPERTY = new PropertyDescriptor.Builder()
			.name("VERSION_DELETE_PROPERTY")
			.displayName("Version delete property")
			.description("Property that marks a version as a delete, as with ldes:versionDeletePath. " +
					"Only used when a version delete object is set.")
			.required(false)
			.defaultValue("http://www.w3.org/1999/02/22-rdf-syntax-ns#type")
			.addValidator(StandardValidators.URI_VALIDATOR)
			.build();

	public static final PropertyDescriptor VERSION_DELETE_OBJECT = new PropertyDescriptor.Builder()
			.name("VERSION_DELETE_OBJECT")
			.displayName("Version delete object")
			.description("Object of the version delete property that marks a version as a delete, as with " +
					"ldes:versionDeleteObject, such as https://www.w3.org/ns/activitystreams#Delete. " +
					"A deleted version materialises to an empty set of triples. When not set, deletes are not " +
					"recognised and every version materialises to a state.")
			.required(false)
			.addValidator(StandardValidators.URI_VALIDATOR)
			.build();

	public static boolean restrictToMembers(final ProcessContext context) {
		return TRUE.equals(context.getProperty(RESTRICT_TO_MEMBERS).asBoolean());
	}

	public static String getVersionOfProperty(final ProcessContext context) {
		return context.getProperty(VERSION_OF_PROPERTY).getValue();
	}

	public static String getVersionDeleteProperty(final ProcessContext context) {
		return context.getProperty(VERSION_DELETE_PROPERTY).getValue();
	}

	public static String getVersionDeleteObject(final ProcessContext context) {
		return context.getProperty(VERSION_DELETE_OBJECT).getValue();
	}
}
