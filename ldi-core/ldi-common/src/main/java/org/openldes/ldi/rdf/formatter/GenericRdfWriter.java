package org.openldes.ldi.rdf.formatter;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.riot.RDFWriter;
import org.apache.jena.riot.RDFWriterBuilder;

import org.openldes.ldi.types.DatasetBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.OutputStream;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.openldes.ldi.rdf.formatter.PrefixAdder.addPrefixesToDataset;
import static org.openldes.ldi.rdf.formatter.PrefixAdder.addPrefixesToModel;

/**
 * Default implementation of the LdiRdfWriter
 */
public class GenericRdfWriter implements LdiRdfWriter {
	private static final Logger log = LoggerFactory.getLogger(GenericRdfWriter.class);
	private static final Set<Lang> warnedLangs = ConcurrentHashMap.newKeySet();
	private final Lang lang;

	private final RDFWriterBuilder rdfWriter;
	private final String contentType;

	public GenericRdfWriter(LdiRdfWriterProperties properties) {
		lang = properties.getLang();
		contentType = properties.getLang().getHeaderString();
		this.rdfWriter = RDFWriter.create().lang(properties.getLang());
	}

	@Override
	public String getContentType() {
		return contentType;
	}

	@Override
	public String write(Model model) {
		return rdfWriter.source(addPrefixesToModel(model)).asString();
	}

	@Override
	public void writeToOutputStream(Model model, OutputStream outputStream) {
		rdfWriter.source(addPrefixesToModel(model)).output(outputStream);
	}

	@Override
	public String writeDataset(Dataset dataset) {
		if (!writesNamedGraphs(dataset)) {
			return write(dataset.getDefaultModel());
		}
		return rdfWriter.source(addPrefixesToDataset(dataset)).asString();
	}

	@Override
	public void writeDatasetToOutputStream(Dataset dataset, OutputStream outputStream) {
		if (!writesNamedGraphs(dataset)) {
			writeToOutputStream(dataset.getDefaultModel(), outputStream);
			return;
		}
		rdfWriter.source(addPrefixesToDataset(dataset)).output(outputStream);
	}

	/**
	 * @return true when the dataset holds named graphs that the configured format can write. When the format can not
	 * write named graphs, a warning is logged the first time this happens for that format.
	 */
	private boolean writesNamedGraphs(Dataset dataset) {
		if (!DatasetBridge.hasNamedGraphs(dataset)) {
			return false;
		}
		if (RDFLanguages.isQuads(lang)) {
			return true;
		}
		if (warnedLangs.add(lang)) {
			log.atWarn().log("{} can not hold named graphs: only the default graph of each member is written. " +
					"Use a quad format such as TriG, N-Quads or JSON-LD to keep named graphs.", lang.getLabel());
		}
		return false;
	}
}
