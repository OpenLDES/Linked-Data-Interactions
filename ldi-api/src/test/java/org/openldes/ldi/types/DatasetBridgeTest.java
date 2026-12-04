package org.openldes.ldi.types;

import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class DatasetBridgeTest {
	private static final String TRIG = """
			<http://ex/s> <http://ex/p> "default" .
			<http://ex/g> { <http://ex/s> <http://ex/p> "named" . }
			""";
	private static final String TRIG_WITH_BLANK_GRAPH = """
			_:g { <http://ex/s> <http://ex/p> "blank graph" . }
			""";

	private static Dataset trig(String content) {
		return RDFParser.fromString(content, Lang.TRIG).toDataset();
	}

	private static Model turtle() {
		return RDFParser.fromString("<http://ex/s> <http://ex/p> \"default\" .", Lang.TURTLE).toModel();
	}

	@Test
	void modelSurvivesRoundTripAsSameInstance() {
		final Model model = turtle();

		final Dataset dataset = DatasetBridge.toDataset(model);

		assertSame(model, dataset.getDefaultModel());
		assertSame(model, DatasetBridge.toModel(dataset, this));
		assertFalse(DatasetBridge.hasNamedGraphs(dataset));
	}

	@Test
	void namedGraphsAreDetected_includingBlankNodeNames() {
		assertTrue(DatasetBridge.hasNamedGraphs(trig(TRIG)));
		assertTrue(DatasetBridge.hasNamedGraphs(trig(TRIG_WITH_BLANK_GRAPH)));
	}

	@Test
	void modelOnlyComponentReceivesDefaultGraph() {
		final Model model = DatasetBridge.toModel(trig(TRIG), this);

		assertEquals(1, model.size());
		assertTrue(model.listObjects().toList().stream().anyMatch(o -> o.toString().equals("default")));
	}

	@Test
	void readOnlyUnionHoldsAllGraphs() {
		assertEquals(2, DatasetBridge.readOnlyUnion(trig(TRIG)).size());
	}

	@Test
	void outputDispatch() {
		final Dataset dataset = trig(TRIG);
		final List<Model> legacyReceived = new ArrayList<>();
		final List<Dataset> datasetReceived = new ArrayList<>();
		final LdiOutput legacy = legacyReceived::add;
		final LdiDatasetOutput datasetAware = datasetReceived::add;

		DatasetBridge.accept(legacy, dataset);
		DatasetBridge.accept(datasetAware, dataset);

		assertEquals(1, legacyReceived.getFirst().size());
		assertSame(dataset, datasetReceived.getFirst());
	}

	@Test
	void legacyOneToOneTransformerDropsNamedGraphs() {
		final LdiOneToOneTransformer identity = model -> model;

		final Dataset result = DatasetBridge.transform(identity, trig(TRIG));

		assertFalse(DatasetBridge.hasNamedGraphs(result));
		assertEquals(1, result.getDefaultModel().size());
	}

	@Test
	void datasetOneToManyTransformerKeepsNamedGraphs() {
		final LdiDatasetOneToManyTransformer identity = List::of;
		final Dataset dataset = trig(TRIG);

		assertSame(dataset, DatasetBridge.transform(identity, dataset).getFirst());
		assertEquals(1, identity.transform(turtle()).getFirst().size());
	}

	@Test
	void adapterDispatch() {
		final Model model = turtle();
		final LdiAdapter legacy = content -> Stream.of(model);
		final Dataset dataset = trig(TRIG);
		final LdiDatasetAdapter datasetAware = content -> Stream.of(dataset);
		final LdiAdapter.Content content = LdiAdapter.Content.of("", "text/turtle");

		assertSame(model, DatasetBridge.apply(legacy, content).toList().getFirst().getDefaultModel());
		assertSame(dataset, DatasetBridge.apply(datasetAware, content).toList().getFirst());
		assertEquals(1, datasetAware.apply(content).toList().getFirst().size());
	}
}
