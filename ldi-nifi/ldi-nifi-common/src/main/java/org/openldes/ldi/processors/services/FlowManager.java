package org.openldes.ldi.processors.services;

import org.openldes.ldi.processors.exceptions.ContentRetrievalException;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.riot.RDFParser;
import org.apache.nifi.flowfile.FlowFile;
import org.apache.nifi.flowfile.attributes.CoreAttributes;
import org.apache.nifi.processor.ProcessSession;
import org.apache.nifi.processor.Relationship;
import org.openldes.ldi.types.DatasetBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class FlowManager {

	private static final Logger LOGGER = LoggerFactory.getLogger(FlowManager.class);

	private static final Set<Lang> warnedLangs = ConcurrentHashMap.newKeySet();

	private static Long counter = -1L;

	private FlowManager() {
	}

	public static String receiveData(ProcessSession session, FlowFile flowFile) {
		return receiveData(session, flowFile, new ByteArrayOutputStream());
	}

	public static String receiveData(ProcessSession session, FlowFile flowFile, ByteArrayOutputStream baos) {
		if (flowFile == null) {
			return null;
		}

		try {
			session.exportTo(flowFile, baos);
			baos.close();

			return baos.toString();
		} catch (Exception e) {
			throw new ContentRetrievalException(flowFile.getId(), e);
		}
	}

	public static Model receiveDataAsModel(ProcessSession session, FlowFile flowFile, Lang sourceFormat) {
		ByteArrayOutputStream rdfStream = new ByteArrayOutputStream();
		session.exportTo(flowFile, rdfStream);

		return RDFParser
				.source(new ByteArrayInputStream(rdfStream.toByteArray()))
				.lang(sourceFormat)
				.build()
				.toModel();
	}

	/**
	 * Reads the flowfile as linked data that may hold named graphs. Content in a quad format, such as TriG, N-Quads
	 * or JSON-LD, keeps its named graphs; content in a triple format is read exactly as by
	 * {@link #receiveDataAsModel(ProcessSession, FlowFile, Lang)}.
	 */
	public static Dataset receiveDataAsDataset(ProcessSession session, FlowFile flowFile, Lang sourceFormat) {
		if (sourceFormat == null || !RDFLanguages.isQuads(sourceFormat)) {
			return DatasetBridge.toDataset(receiveDataAsModel(session, flowFile, sourceFormat));
		}
		ByteArrayOutputStream rdfStream = new ByteArrayOutputStream();
		session.exportTo(flowFile, rdfStream);

		final Dataset dataset = DatasetBridge.createDataset();
		RDFParser
				.source(new ByteArrayInputStream(rdfStream.toByteArray()))
				.lang(sourceFormat)
				.build()
				.parse(dataset);
		return dataset;
	}

	/**
	 * Writes linked data that may hold named graphs to a new flowfile. Linked data without named graphs is written
	 * exactly as by {@link #sendRDFToRelation(ProcessSession, Model, Relationship, Lang)}.
	 */
	public static void sendDatasetToRelation(ProcessSession session, Dataset dataset, Relationship relationship, Lang lang) {
		sendDatasetToRelation(session, session.create(), dataset, relationship, lang);
	}

	/**
	 * Writes linked data that may hold named graphs to the flowfile. Linked data without named graphs is written
	 * exactly as by {@link #sendRDFToRelation(ProcessSession, FlowFile, Model, Relationship, Lang)}. Named graphs are
	 * only written in a quad format, such as TriG, N-Quads or JSON-LD; in a triple format only the default graph is
	 * written, and a warning is logged the first time this happens for that format.
	 */
	public static void sendDatasetToRelation(ProcessSession session, FlowFile flowFile, Dataset dataset,
	                                         Relationship relationship, Lang dataDestinationFormat) {
		if (dataset == null) {
			return;
		}
		if (!DatasetBridge.hasNamedGraphs(dataset) || !writesNamedGraphs(dataDestinationFormat)) {
			sendRDFToRelation(session, flowFile, dataset.getDefaultModel(), relationship, dataDestinationFormat);
			return;
		}
		final String contentType = dataDestinationFormat.getContentType().toHeaderString();
		session.write(flowFile, out -> RDFDataMgr.write(out, dataset, dataDestinationFormat));
		session.putAttribute(flowFile, CoreAttributes.MIME_TYPE.key(), contentType);
		transferFlowFile(session, flowFile, relationship, contentType);
	}

	private static boolean writesNamedGraphs(Lang lang) {
		if (RDFLanguages.isQuads(lang)) {
			return true;
		}
		if (warnedLangs.add(lang)) {
			LOGGER.warn("{} can not hold named graphs: only the default graph of each member is written. " +
					"Use a quad format such as TriG, N-Quads or JSON-LD to keep named graphs.", lang.getLabel());
		}
		return false;
	}

	public static void sendRDFToRelation(ProcessSession session, Model model, Relationship relationship, Lang lang) {
		sendRDFToRelation(session, session.create(), model, relationship, lang);
	}

	public static void sendRDFToRelation(ProcessSession session, FlowFile flowFile, String data,
	                                     Relationship relationship, Lang lang) {
		sendRDFToRelation(session, flowFile, data, relationship, lang.getContentType().toHeaderString());
	}

	public static void sendRDFToRelation(ProcessSession session, FlowFile flowFile, String data,
	                                     Relationship relationship, String contentType) {
		if (data != null) {
			session.write(flowFile, out -> out.write(data.getBytes()));
			session.putAttribute(flowFile, CoreAttributes.MIME_TYPE.key(), contentType);
			transferFlowFile(session, flowFile, relationship, contentType);
		}
	}

	public static void sendRDFToRelation(ProcessSession session, FlowFile flowFile, Model model,
	                                     Relationship relationship, Lang dataDestinationFormat) {
		if (model != null) {
			final String contentType = dataDestinationFormat.getContentType().toHeaderString();
			session.write(flowFile, out -> RDFDataMgr.write(out, model, dataDestinationFormat));
			session.putAttribute(flowFile, CoreAttributes.MIME_TYPE.key(), contentType);
			transferFlowFile(session, flowFile, relationship, contentType);
		}
	}

	private static void transferFlowFile(ProcessSession session, FlowFile flowFile, Relationship relationship, String contentType) {
		session.transfer(flowFile, relationship);
		counter++;
		LOGGER.debug("TRANSFER: sent member #{} (content-type: {})", counter, contentType);
	}

	public static final Relationship SUCCESS = new Relationship.Builder()
			.name("success")
			.description("Success relationship")
			.build();

	public static final Relationship FAILURE = new Relationship.Builder()
			.name("failure")
			.description("Failure relationship")
			.build();
}
