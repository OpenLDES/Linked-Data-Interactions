package ldes.client.treenodesupplier.domain.entities;

import ldes.client.treenodefetcher.domain.valueobjects.MutabilityStatus;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class TreeNodeRecord {
	private final String treeNodeUrl;
	private TreeNodeStatus treeNodeStatus;
	private LocalDateTime earliestNextVisit;
	private final List<String> memberIds;
	private String origin;

	public TreeNodeRecord(String treeNodeUrl) {
		this(treeNodeUrl, (String) null);
	}

	/**
	 * @param treeNodeUrl the url of the TreeNode
	 * @param origin      the starting url from which this TreeNode was discovered, or <code>null</code> if unknown
	 */
	public TreeNodeRecord(String treeNodeUrl, String origin) {
		this(treeNodeUrl, TreeNodeStatus.NOT_VISITED, LocalDateTime.now(), new ArrayList<>(), origin);
	}

	public TreeNodeRecord(String treeNodeUrl, TreeNodeStatus treeNodeStatus, LocalDateTime earliestNextVisit, List<String> memberIds) {
		this(treeNodeUrl, treeNodeStatus, earliestNextVisit, memberIds, null);
	}

	public TreeNodeRecord(String treeNodeUrl, TreeNodeStatus treeNodeStatus, LocalDateTime earliestNextVisit, List<String> memberIds, String origin) {
		this.treeNodeUrl = treeNodeUrl;
		this.treeNodeStatus = treeNodeStatus;
		this.earliestNextVisit = earliestNextVisit;
		this.memberIds = memberIds;
		this.origin = origin;
	}

	/**
	 * Creates a record for a starting url: a TreeNode that is its own origin
	 */
	public static TreeNodeRecord startingNode(String treeNodeUrl) {
		return new TreeNodeRecord(treeNodeUrl, treeNodeUrl);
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
	 * @return a list of all the id of all the members that are part of this TreeNode
	 */
	public List<String> getMemberIds() {
		return memberIds;
	}

	/**
	 * @return the starting url from which this TreeNode was discovered, or <code>null</code> when it is unknown,
	 * e.g. for state persisted by an older version of the client
	 */
	public String getOrigin() {
		return origin;
	}

	/**
	 * @return <code>true</code> if this TreeNode is a starting url, i.e. it is its own origin
	 */
	public boolean isStartingNode() {
		return treeNodeUrl.equals(origin);
	}

	/**
	 * Makes this TreeNode a starting url. TreeNodes discovered from now on through its relations get it as origin.
	 */
	public void markAsStartingNode() {
		this.origin = treeNodeUrl;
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

	/**
	 * Marks this TreeNode as removed: it is not fetched anymore, and relations pointing to it are not followed.
	 * <br />
	 * The list of members is cleared, the same way as in {@link #markImmutableWithoutUnprocessedMembers()}
	 */
	public void markRemoved() {
		memberIds.clear();
		treeNodeStatus = TreeNodeStatus.REMOVED;
	}

	/**
	 * Makes a removed TreeNode processable again: it will be fetched as if it was never visited.
	 */
	public void markNotVisited() {
		treeNodeStatus = TreeNodeStatus.NOT_VISITED;
		earliestNextVisit = LocalDateTime.now();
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
