package ldes.client.treenodesupplier.repository.inmemory;

import ldes.client.treenodesupplier.domain.entities.TreeNodeRecord;
import ldes.client.treenodesupplier.domain.services.TreeNodeRecordComparator;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;
import ldes.client.treenodesupplier.repository.TreeNodeRecordRepository;

import java.util.*;
import java.util.stream.Stream;

public class InMemoryTreeNodeRecordRepository implements TreeNodeRecordRepository {

	private Set<TreeNodeRecord> notVisited = new LinkedHashSet<>();
	private PriorityQueue<TreeNodeRecord> mutableAndActive = new PriorityQueue<>(new TreeNodeRecordComparator());
	private Set<TreeNodeRecord> immutable = new HashSet<>();
	private Set<TreeNodeRecord> almostImmutable = new HashSet<>();
	private Set<TreeNodeRecord> removed = new HashSet<>();

	/**
	 * Stores the record in the collection that matches its status, and takes it out of every other collection,
	 * so a record is always in exactly one collection
	 */
	public void saveTreeNodeRecord(TreeNodeRecord treeNodeRecord) {
		allCollections().forEach(treeNodeRecords -> treeNodeRecords.remove(treeNodeRecord));
		collectionFor(treeNodeRecord.getTreeNodeStatus()).add(treeNodeRecord);
	}

	public boolean existsById(String treeNodeId) {
		TreeNodeRecord treeNodeRecord = new TreeNodeRecord(treeNodeId);
		return allCollections().anyMatch(treeNodeRecords -> treeNodeRecords.contains(treeNodeRecord));
	}

	@Override
	public boolean containsTreeNodeRecords() {
		return allCollections().anyMatch(treeNodeRecords -> !treeNodeRecords.isEmpty());
	}

	@Override
	public void resetContext() {
		// no context to reset
	}

	public boolean existsByIdAndStatus(String treeNodeId, TreeNodeStatus treeNodeStatus) {
		return collectionFor(treeNodeStatus).contains(new TreeNodeRecord(treeNodeId));
	}

	@Override
	public Optional<TreeNodeRecord> getTreeNodeRecordById(String treeNodeId) {
		return allRecords()
				.filter(treeNodeRecord -> treeNodeRecord.getTreeNodeUrl().equals(treeNodeId))
				.findFirst();
	}

	@Override
	public List<TreeNodeRecord> getTreeNodeRecordsByOrigin(String origin) {
		return allRecords()
				.filter(treeNodeRecord -> Objects.equals(treeNodeRecord.getOrigin(), origin))
				.toList();
	}

	@Override
	public List<TreeNodeRecord> getStartingTreeNodeRecords() {
		return allRecords()
				.filter(TreeNodeRecord::isStartingNode)
				.toList();
	}

	@Override
	public void destroyState() {
		notVisited = new LinkedHashSet<>();
		mutableAndActive = new PriorityQueue<>(new TreeNodeRecordComparator());
		immutable = new HashSet<>();
		almostImmutable = new HashSet<>();
		removed = new HashSet<>();
	}

	/**
	 * Returns the record without taking it out of the repository: the record stays where it is until it is saved again
	 */
	public Optional<TreeNodeRecord> getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus treeNodeStatus) {
		if (treeNodeStatus == TreeNodeStatus.MUTABLE_AND_ACTIVE) {
			return Optional.ofNullable(mutableAndActive.peek());
		}
		return collectionFor(treeNodeStatus).stream().findFirst();
	}

	private Collection<TreeNodeRecord> collectionFor(TreeNodeStatus treeNodeStatus) {
		return switch (treeNodeStatus) {
			case NOT_VISITED -> notVisited;
			case MUTABLE_AND_ACTIVE -> mutableAndActive;
			case IMMUTABLE_WITH_UNPROCESSED_MEMBERS -> almostImmutable;
			case IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS -> immutable;
			case REMOVED -> removed;
		};
	}

	private Stream<Collection<TreeNodeRecord>> allCollections() {
		return Stream.of(notVisited, mutableAndActive, almostImmutable, immutable, removed);
	}

	private Stream<TreeNodeRecord> allRecords() {
		return allCollections().flatMap(Collection::stream);
	}
}
