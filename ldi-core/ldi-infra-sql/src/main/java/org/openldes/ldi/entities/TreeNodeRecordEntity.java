package org.openldes.ldi.entities;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "treenode", indexes = {
		@Index(name = "treenoderecordentity_treenodeurl_treenodestatus", columnList = "treeNodeUrl,treeNodeStatus"),
		@Index(name = "treenoderecordentity_treenodestatus_earliestnextvisit", columnList = "treeNodeStatus,earliestNextVisit"),
		@Index(name = "treenoderecordentity_origin", columnList = "origin")
})
@NamedQuery(name = "TreeNode.getAll", query = "SELECT t FROM TreeNodeRecordEntity t")
@NamedQuery(name = "TreeNode.getById", query = "SELECT t FROM TreeNodeRecordEntity t WHERE t.id = :id")
@NamedQuery(name = "TreeNode.getByIdAndStatus", query = "SELECT t FROM TreeNodeRecordEntity t WHERE t.id = :id and t.treeNodeStatus = :treeNodeStatus")
@NamedQuery(name = "TreeNode.getByStatusAndDate", query = "SELECT t FROM TreeNodeRecordEntity t WHERE t.treeNodeStatus = :treeNodeStatus ORDER BY t.earliestNextVisit")
@NamedQuery(name = "TreeNode.getByOrigin", query = "SELECT t FROM TreeNodeRecordEntity t WHERE t.origin = :origin")
@NamedQuery(name = "TreeNode.getStartingNodes", query = "SELECT t FROM TreeNodeRecordEntity t WHERE t.origin = t.treeNodeUrl")
public class TreeNodeRecordEntity {

	@Id
	@Column(columnDefinition = "text", length = 10485760)
	private String treeNodeUrl;
	private String treeNodeStatus;
	private LocalDateTime earliestNextVisit;
	@Column
	@ElementCollection(targetClass = String.class)
	private List<String> members;
	@Column(columnDefinition = "text", length = 10485760)
	private String origin;

	public TreeNodeRecordEntity() {
	}

	public TreeNodeRecordEntity(String treeNodeUrl, String treeNodeStatus, LocalDateTime earliestNextVisit, List<String> members, String origin) {
		this(treeNodeUrl, treeNodeStatus, earliestNextVisit, members);
		this.origin = origin;
	}

	public TreeNodeRecordEntity(String treeNodeUrl, String treeNodeStatus, LocalDateTime earliestNextVisit, List<String> members) {
		this.treeNodeUrl = treeNodeUrl;
		this.treeNodeStatus = treeNodeStatus;
		this.earliestNextVisit = earliestNextVisit;
		this.members = members;
	}

	public String getTreeNodeUrl() {
		return treeNodeUrl;
	}

	public String getTreeNodeStatus() {
		return treeNodeStatus;
	}

	public LocalDateTime getEarliestNextVisit() {
		return earliestNextVisit;
	}

	public List<String> getMembers() {
		return members;
	}

	public void setTreeNodeUrl(String treeNodeUrl) {
		this.treeNodeUrl = treeNodeUrl;
	}

	public void setTreeNodeStatus(String treeNodeStatus) {
		this.treeNodeStatus = treeNodeStatus;
	}

	public void setEarliestNextVisit(LocalDateTime earliestNextVisit) {
		this.earliestNextVisit = earliestNextVisit;
	}

	public void setMembers(List<String> members) {
		this.members = members;
	}

	/**
	 * @return the starting url from which this tree node was discovered, or <code>null</code> when unknown
	 */
	public String getOrigin() {
		return origin;
	}

	public void setOrigin(String origin) {
		this.origin = origin;
	}
}
