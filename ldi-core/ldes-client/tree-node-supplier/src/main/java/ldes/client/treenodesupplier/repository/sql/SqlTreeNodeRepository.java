package ldes.client.treenodesupplier.repository.sql;

import org.openldes.ldi.entities.TreeNodeRecordEntity;
import ldes.client.treenodesupplier.domain.entities.TreeNodeRecord;
import ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus;
import ldes.client.treenodesupplier.repository.TreeNodeRecordRepository;
import ldes.client.treenodesupplier.repository.mapper.TreeNodeRecordEntityMapper;

import javax.persistence.EntityManager;
import java.util.List;
import java.util.Optional;

public class SqlTreeNodeRepository implements TreeNodeRecordRepository {
	private final EntityManager entityManager;

	public SqlTreeNodeRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	@Override
	public void saveTreeNodeRecord(TreeNodeRecord treeNodeRecord) {
		TreeNodeRecordEntity memberRecordEntity = TreeNodeRecordEntityMapper.fromTreeNodeRecord(treeNodeRecord);
		entityManager.getTransaction().begin();
		entityManager.merge(memberRecordEntity);
		entityManager.getTransaction().commit();
	}

	@Override
	public boolean existsById(String treeNodeId) {
		return entityManager
				.createNamedQuery("TreeNode.getById", TreeNodeRecordEntity.class)
				.setParameter("id", treeNodeId)
				.setMaxResults(1)
				.getResultStream()
				.findFirst()
				.isPresent();
	}

	@Override
	public Optional<TreeNodeRecord> getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus treeNodeStatus) {
		return entityManager
				.createNamedQuery("TreeNode.getByStatusAndDate", TreeNodeRecordEntity.class)
				.setParameter("treeNodeStatus", treeNodeStatus.name())
				.setMaxResults(1)
				.getResultStream()
				.findFirst()
				.map(TreeNodeRecordEntityMapper::toTreeNode);
	}

	@Override
	public boolean existsByIdAndStatus(String treeNodeId, TreeNodeStatus treeNodeStatus) {
		return entityManager
				.createNamedQuery("TreeNode.getByIdAndStatus", TreeNodeRecordEntity.class)
				.setParameter("id", treeNodeId)
				.setParameter("treeNodeStatus", treeNodeStatus.name())
				.setMaxResults(1)
				.getResultStream()
				.findFirst()
				.isPresent();
	}

	@Override
	public Optional<TreeNodeRecord> getTreeNodeRecordById(String treeNodeId) {
		return entityManager
				.createNamedQuery("TreeNode.getById", TreeNodeRecordEntity.class)
				.setParameter("id", treeNodeId)
				.setMaxResults(1)
				.getResultStream()
				.findFirst()
				.map(TreeNodeRecordEntityMapper::toTreeNode);
	}

	@Override
	public List<TreeNodeRecord> getTreeNodeRecordsByOrigin(String origin) {
		return entityManager
				.createNamedQuery("TreeNode.getByOrigin", TreeNodeRecordEntity.class)
				.setParameter("origin", origin)
				.getResultStream()
				.map(TreeNodeRecordEntityMapper::toTreeNode)
				.toList();
	}

	@Override
	public List<TreeNodeRecord> getStartingTreeNodeRecords() {
		return entityManager
				.createNamedQuery("TreeNode.getStartingNodes", TreeNodeRecordEntity.class)
				.getResultStream()
				.map(TreeNodeRecordEntityMapper::toTreeNode)
				.toList();
	}

	@Override
	public void destroyState() {
		if (entityManager.isOpen()) {
			entityManager.close();
		}
	}

	@Override
	public boolean containsTreeNodeRecords() {
		return entityManager
				.createNamedQuery("TreeNode.getAll", TreeNodeRecordEntity.class)
				.setMaxResults(1)
				.getResultStream()
				.findFirst()
				.isPresent();
	}

	@Override
	public void resetContext() {
		entityManager.clear();
	}

}
