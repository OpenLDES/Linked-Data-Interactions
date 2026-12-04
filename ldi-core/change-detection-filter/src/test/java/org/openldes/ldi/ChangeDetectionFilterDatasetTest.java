package org.openldes.ldi;

import org.apache.jena.query.Dataset;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.junit.jupiter.api.Test;
import org.openldes.ldi.repositories.inmemory.InMemoryHashedStateMemberRepository;

import static org.junit.jupiter.api.Assertions.*;

class ChangeDetectionFilterDatasetTest {
	private static Dataset state(String value) {
		return RDFParser.fromString("""
				<http://ex/member> { <http://ex/member> <http://ex/p> "%s" . }
				""".formatted(value), Lang.TRIG).toDataset();
	}

	@Test
	void sameStateInNamedGraphIsFilteredOut_changedStateIsPassedOn() {
		final ChangeDetectionFilter filter = new ChangeDetectionFilter(new InMemoryHashedStateMemberRepository());

		assertFalse(filter.transformDataset(state("a")).isEmpty());
		assertTrue(filter.transformDataset(state("a")).isEmpty());
		assertFalse(filter.transformDataset(state("b")).isEmpty());
	}

	@Test
	void sameTriplesInDifferentGraphsAreDifferentStates() {
		final ChangeDetectionFilter filter = new ChangeDetectionFilter(new InMemoryHashedStateMemberRepository());
		final Dataset inOtherGraph = RDFParser.fromString("""
				<http://ex/other> { <http://ex/member> <http://ex/p> "a" . }
				""", Lang.TRIG).toDataset();

		assertFalse(filter.transformDataset(state("a")).isEmpty());
		assertFalse(filter.transformDataset(inOtherGraph).isEmpty());
	}
}
