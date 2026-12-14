package ldes.client.treenodesupplier.repository.inmemory;

import ldes.client.treenodefetcher.domain.valueobjects.MutabilityStatus;
import ldes.client.treenodesupplier.domain.entities.TreeNodeRecord;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryTreeNodeRecordRepositoryTest {
	private InMemoryTreeNodeRecordRepository repository;

	@BeforeEach
	void setUp() {
		repository = new InMemoryTreeNodeRecordRepository();
	}

	@Test
	void when_RecordChangesStatus_then_ItIsOnlyFoundWithItsNewStatus() {
		final TreeNodeRecord treeNodeRecord = TreeNodeRecord.startingNode("a");
		repository.saveTreeNodeRecord(treeNodeRecord);

		treeNodeRecord.markRemoved();
		repository.saveTreeNodeRecord(treeNodeRecord);

		assertThat(repository.existsByIdAndStatus("a", TreeNodeStatus.REMOVED)).isTrue();
		assertThat(repository.existsByIdAndStatus("a", TreeNodeStatus.NOT_VISITED)).isFalse();
		assertThat(repository.existsById("a")).isTrue();
		assertThat(repository.containsTreeNodeRecords()).isTrue();
		assertThat(repository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.NOT_VISITED)).isEmpty();

		treeNodeRecord.markNotVisited();
		repository.saveTreeNodeRecord(treeNodeRecord);

		assertThat(repository.existsByIdAndStatus("a", TreeNodeStatus.REMOVED)).isFalse();
		assertThat(repository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.NOT_VISITED)).contains(treeNodeRecord);
	}

	@Test
	void when_RecordIsImmutableWithUnprocessedMembers_then_ItExists() {
		final TreeNodeRecord treeNodeRecord = new TreeNodeRecord("a");
		treeNodeRecord.updateStatus(MutabilityStatus.ofHeader("public, max-age=604800, immutable"));
		repository.saveTreeNodeRecord(treeNodeRecord);

		assertThat(repository.existsById("a")).isTrue();
	}

	@Test
	void when_MutableRecordIsSelected_then_ItStaysInTheRepositoryUntilSavedAgain() {
		final TreeNodeRecord treeNodeRecord = new TreeNodeRecord("a", TreeNodeStatus.MUTABLE_AND_ACTIVE, LocalDateTime.now(), new ArrayList<>());
		repository.saveTreeNodeRecord(treeNodeRecord);

		assertThat(repository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.MUTABLE_AND_ACTIVE)).contains(treeNodeRecord);
		assertThat(repository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.MUTABLE_AND_ACTIVE)).contains(treeNodeRecord);
		assertThat(repository.existsById("a")).isTrue();
	}

	@Test
	void test_getByOriginAndStartingRecords() {
		repository.saveTreeNodeRecord(TreeNodeRecord.startingNode("a"));
		repository.saveTreeNodeRecord(new TreeNodeRecord("a/2", "a"));
		repository.saveTreeNodeRecord(TreeNodeRecord.startingNode("b"));
		repository.saveTreeNodeRecord(new TreeNodeRecord("legacy"));

		assertThat(repository.getTreeNodeRecordsByOrigin("a")).extracting(TreeNodeRecord::getTreeNodeUrl)
				.containsExactlyInAnyOrder("a", "a/2");
		assertThat(repository.getStartingTreeNodeRecords()).extracting(TreeNodeRecord::getTreeNodeUrl)
				.containsExactlyInAnyOrder("a", "b");
		assertThat(repository.getTreeNodeRecordById("a/2")).map(TreeNodeRecord::getOrigin).contains("a");
		assertThat(repository.getTreeNodeRecordById("unknown")).isEmpty();
	}

	@Test
	void when_StateIsDestroyed_then_NoRecordsAreLeft() {
		repository.saveTreeNodeRecord(TreeNodeRecord.startingNode("a"));
		final TreeNodeRecord removed = TreeNodeRecord.startingNode("b");
		removed.markRemoved();
		repository.saveTreeNodeRecord(removed);

		repository.destroyState();

		assertThat(repository.containsTreeNodeRecords()).isFalse();
	}
}
