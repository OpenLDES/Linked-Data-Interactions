package ldes.client.treenodesupplier.domain.entities;

import ldes.client.treenodefetcher.domain.valueobjects.MutabilityStatus;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class TreeNodeRecord {
	private final String treeNodeUrl;
	private TreeNodeStatus treeNodeStatus;
	private LocalDateTime earliestNextVisit;
	/**
	 * The ids of the received members, kept as a set so recognising an already
	 * received member does not scan every id of a fragment that holds many.
	 * Insertion order is retained because the order the members were received in
	 * is the most useful one to persist.
	 */
	private final Set<String> memberIds;
	private String etag;

	public TreeNodeRecord(String treeNodeUrl) {
		this(treeNodeUrl, TreeNodeStatus.NOT_VISITED, LocalDateTime.now(ZoneId.systemDefault()), List.of());
	}

	public TreeNodeRecord(String treeNodeUrl, TreeNodeStatus treeNodeStatus, LocalDateTime earliestNextVisit, List<String> memberIds) {
		this(treeNodeUrl, treeNodeStatus, earliestNextVisit, memberIds, null);
	}

	public TreeNodeRecord(String treeNodeUrl, TreeNodeStatus treeNodeStatus, LocalDateTime earliestNextVisit, List<String> memberIds, String etag) {
		this.treeNodeUrl = treeNodeUrl;
		this.treeNodeStatus = treeNodeStatus;
		this.earliestNextVisit = earliestNextVisit;
		this.memberIds = memberIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(memberIds);
		this.etag = etag;
	}

	public String getTreeNodeUrl() {
		return treeNodeUrl;
	}

	/**
	 * @return a representation of how much of this TreeNode has been processed
	 */
	public TreeNodeStatus getTreeNodeStatus() {
		return treeNodeStatus;
	}

	/**
	 * Keeps track when this TreeNode could be changed at the earliest, fetching this TreeNode again before this
	 * timestamp is pointless
	 *
	 * @return a timestamp suggesting when to fetch this TreeNode again
	 */
	public LocalDateTime getEarliestNextVisit() {
		return earliestNextVisit;
	}

	/**
	 * @return a list of all the id of all the members that are part of this TreeNode.
	 * The list is a modifiable copy, because the persistence layer takes ownership
	 * of it and adds to it.
	 */
	public List<String> getMemberIds() {
		return new ArrayList<>(memberIds);
	}

	public String getEtag() {
		return etag;
	}

	public void updateEtag(String etag) {
		this.etag = etag;
	}

	/**
	 * Updates the TreeNodeStatus based on the mutabilityStatus received from the HTTP response
	 */
	public void updateStatus(MutabilityStatus mutabilityStatus) {
		if (mutabilityStatus.isMutable()) {
			treeNodeStatus = TreeNodeStatus.MUTABLE_AND_ACTIVE;
		} else {
			treeNodeStatus = TreeNodeStatus.IMMUTABLE_WITH_UNPROCESSED_MEMBERS;
		}
		earliestNextVisit = mutabilityStatus.getEarliestNextVisit();
	}

	/**
	 * Check whether the member has already been received
	 *
	 * @param memberId the id of the member that needs to be checked
	 * @return <code>true</code> if the member is new, <code>false</code> if the member has already been received before
	 */
	public boolean hasReceived(String memberId) {
		return memberIds.contains(memberId);
	}

	/**
	 * Add newly received members to this TreeNode
	 *
	 * @param receivedMemberIds the ids of the new members
	 */
	public void addToReceived(List<String> receivedMemberIds) {
		memberIds.addAll(receivedMemberIds);
	}

	/**
	 * Marks this TreeNode as completely processed.
	 * <br />
	 * To save some resources, the list of members is cleared, as it does not matter anymore which members of
	 * this TreeNode have been processed
	 */
	public void markImmutableWithoutUnprocessedMembers() {
		memberIds.clear();
		treeNodeStatus = TreeNodeStatus.IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof TreeNodeRecord that))
			return false;
		return Objects.equals(treeNodeUrl, that.treeNodeUrl);
	}

	@Override
	public int hashCode() {
		return Objects.hash(treeNodeUrl);
	}
}
