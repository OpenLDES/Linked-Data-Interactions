package org.openldes.ldi.processors;

import org.openldes.ldi.VersionMaterialiser;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.RDFLanguages;
import org.apache.nifi.annotation.documentation.CapabilityDescription;
import org.apache.nifi.annotation.documentation.Tags;
import org.apache.nifi.annotation.lifecycle.OnScheduled;
import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.flowfile.FlowFile;
import org.apache.nifi.processor.AbstractProcessor;
import org.apache.nifi.processor.ProcessContext;
import org.apache.nifi.processor.ProcessSession;
import org.apache.nifi.processor.Relationship;

import java.util.List;
import java.util.Set;

import static org.openldes.ldi.processors.config.VersionMaterialisationProcessorProperties.*;
import static org.openldes.ldi.processors.services.FlowManager.*;

@SuppressWarnings("java:S2160") // nifi handles equals/hashcode of processors
@Tags({ "ldes", "openldes" })
@CapabilityDescription("Version materialisation of an LDES stream")
public class VersionMaterialiseProcessor extends AbstractProcessor {
	private VersionMaterialiser versionMaterialiser;

	@Override
	public Set<Relationship> getRelationships() {
		return Set.of(SUCCESS, FAILURE);
	}

	@Override
	public final List<PropertyDescriptor> getSupportedPropertyDescriptors() {
		return List.of(VERSION_OF_PROPERTY, RESTRICT_TO_MEMBERS, VERSION_DELETE_PROPERTY, VERSION_DELETE_OBJECT);
	}

	@OnScheduled
	public void onScheduled(final ProcessContext context) {
		Property isVersionOfProperty = ResourceFactory.createProperty(getVersionOfProperty(context));

		final String versionDeleteObject = getVersionDeleteObject(context);
		final String versionDeleteProperty = getVersionDeleteProperty(context);
		final Property deleteProperty = versionDeleteObject == null || versionDeleteProperty == null
				? null : ResourceFactory.createProperty(versionDeleteProperty);
		final Resource deleteObject = deleteProperty == null ? null : ResourceFactory.createResource(versionDeleteObject);

		versionMaterialiser = new VersionMaterialiser(isVersionOfProperty, restrictToMembers(context),
				deleteProperty, deleteObject);
	}

	@Override
	public void onTrigger(final ProcessContext context, final ProcessSession session) {
		final FlowFile flowFile = session.get();
		if (flowFile != null) {
			try {
				final Model inputModel = receiveDataAsModel(session, flowFile,
						RDFLanguages.contentTypeToLang(flowFile.getAttribute("mime.type")));

				Model result = versionMaterialiser.transform(inputModel);
				sendRDFToRelation(session, flowFile, result, SUCCESS,
						RDFLanguages.contentTypeToLang(flowFile.getAttribute("mime.type")));

			} catch (Exception e) {
				getLogger().error("Error executing version materialisation: {}", e.getMessage());
				session.transfer(flowFile, FAILURE);
			}
		}
	}

}
