package org.openldes.ldi;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RDFParserBuilder;
import org.apache.jena.sparql.util.Context;
import org.openldes.ldi.types.DatasetBridge;
import org.openldes.ldi.types.LdiDatasetAdapter;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.apache.jena.riot.RDFLanguages.contentTypeToLang;

/**
 * Basic adapter that will convert an RDF string to a linked data model.
 * <p>
 * Content in a quad format, such as TriG, N-Quads or JSON-LD, keeps its named graphs.
 */
public class RdfAdapter implements LdiDatasetAdapter {
	private final Context context;

    public RdfAdapter(Context context) {
        this.context = context;
    }

    @Override
	public Stream<Model> apply(Content input) {
		return Stream.of(parser(input).toModel());
	}

	@Override
	public Stream<Dataset> applyDataset(Content input) {
		final Lang lang = contentTypeToLang(input.mimeType());
		if (lang == null || !RDFLanguages.isQuads(lang)) {
			return Stream.of(DatasetBridge.toDataset(parser(input).toModel()));
		}
		final Dataset dataset = DatasetBridge.createDataset();
		parser(input).parse(dataset);
		return Stream.of(dataset);
	}

	private RDFParserBuilder parser(Content input) {
		return RDFParser
				.source(new ByteArrayInputStream(input.content().getBytes(StandardCharsets.UTF_8)))
				.context(context)
				.lang(contentTypeToLang(input.mimeType()));
	}
}
