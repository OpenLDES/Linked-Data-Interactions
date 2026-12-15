package ldes.client.treenodesupplier;

import org.openldes.ldi.requestexecutor.exceptions.HttpRequestException;
import org.openldes.ldi.requestexecutor.executor.RequestExecutor;
import org.openldes.ldi.timestampextractor.TimestampExtractor;
import ldes.client.treenodefetcher.TreeNodeFetcher;
import ldes.client.treenodefetcher.domain.entities.TreeMember;
import ldes.client.treenodefetcher.domain.valueobjects.TreeNodeResponse;
import ldes.client.treenodesupplier.domain.entities.MemberRecord;
import ldes.client.treenodesupplier.domain.entities.TreeNodeRecord;
import ldes.client.treenodesupplier.domain.valueobject.*;
import ldes.client.treenodesupplier.repository.MemberRepository;
import ldes.client.treenodesupplier.repository.TreeNodeRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

import static java.lang.Thread.sleep;
import static ldes.client.treenodesupplier.domain.valueobject.ClientStatus.*;

/**
 * Crawls the LDES, starting from the starting urls, and supplies its members one by one.
 * <p>
 * This class is not thread-safe and must be used from one thread, the crawl thread. The exceptions are
 * {@link #addUrl(String)}, {@link #removeUrl(String)}, {@link #getStartingUrls()} and
 * {@link #hasPendingUrlChanges()}, which can be called from any thread: url changes are queued and applied on the
 * crawl thread before the next fragment is processed.
 */
public class TreeNodeProcessor {

	private static final Logger log = LoggerFactory.getLogger(TreeNodeProcessor.class);
	private static final Duration URL_CHANGES_POLL_INTERVAL = Duration.ofSeconds(1);

	private final TreeNodeRecordRepository treeNodeRecordRepository;
	private final MemberRepository memberRepository;
	private final TreeNodeFetcher treeNodeFetcher;
	private final LdesMetaData ldesMetaData;
	private final RequestExecutor requestExecutor;
	private final Consumer<ClientStatus> clientStatusConsumer;
	private final Queue<UrlChange> pendingUrlChanges = new ConcurrentLinkedQueue<>();
	private final Map<String, TreeNodeStatus> startingUrls = new ConcurrentHashMap<>();
	private MemberRecord memberRecord;

	public TreeNodeProcessor(LdesMetaData ldesMetaData, LdesClientRepositories ldesClientRepositories,
	                         RequestExecutor requestExecutor, TimestampExtractor timestampExtractor,
	                         Consumer<ClientStatus> clientStatusConsumer) {
		this.treeNodeRecordRepository = ldesClientRepositories.treeNodeRecordRepository();
		this.memberRepository = ldesClientRepositories.memberRepository();
		this.requestExecutor = requestExecutor;
		this.clientStatusConsumer = clientStatusConsumer;
		this.treeNodeFetcher = new TreeNodeFetcher(requestExecutor, timestampExtractor);
		this.ldesMetaData = ldesMetaData;
	}

	public void init() {
		if (!treeNodeRecordRepository.containsTreeNodeRecords()) {
			initializeTreeNodeRecordRepository();
		}
		treeNodeRecordRepository.getStartingTreeNodeRecords()
				.forEach(treeNodeRecord -> startingUrls.put(treeNodeRecord.getTreeNodeUrl(), treeNodeRecord.getTreeNodeStatus()));
	}

	public SuppliedMember getMember() {
		removeLastMember();

		Optional<MemberRecord> unprocessedTreeMember = memberRepository.getTreeMember();
		while (unprocessedTreeMember.isEmpty()) {
			applyPendingUrlChanges();
			processTreeNode();
			unprocessedTreeMember = memberRepository.getTreeMember();
		}
		MemberRecord treeMember = unprocessedTreeMember.get();
		SuppliedMember suppliedMember = treeMember.createSuppliedMember();
		memberRecord = treeMember;
		return suppliedMember;
	}

	/**
	 * Queues a starting url to be added to the running client. The url must already be resolved to a TreeNode, e.g.
	 * with {@link StartingTreeNodeSupplier}. The change is applied on the crawl thread, before the next fragment is
	 * processed.
	 * <ul>
	 *     <li>An unknown url becomes a new starting url.</li>
	 *     <li>A removed starting url is processed again, together with every TreeNode that was discovered from it.</li>
	 *     <li>A TreeNode that was discovered from another starting url becomes a starting url itself.</li>
	 *     <li>A starting url that is already active is left unchanged.</li>
	 * </ul>
	 *
	 * @param treeNodeUrl the resolved url of the TreeNode
	 */
	public void addUrl(String treeNodeUrl) {
		pendingUrlChanges.add(new UrlChange(treeNodeUrl, UrlChangeType.ADD));
	}

	/**
	 * Queues a starting url to be removed from the running client. The starting url, and every TreeNode discovered
	 * from it, get the status {@link TreeNodeStatus#REMOVED}: they are not fetched anymore, and relations pointing to
	 * them are not followed. Members that were already fetched are still supplied. The change is applied on the crawl
	 * thread, before the next fragment is processed.
	 *
	 * @param treeNodeUrl the url of the starting TreeNode, as listed by {@link #getStartingUrls()}
	 */
	public void removeUrl(String treeNodeUrl) {
		pendingUrlChanges.add(new UrlChange(treeNodeUrl, UrlChangeType.REMOVE));
	}

	/**
	 * @return a snapshot of the starting urls with the status of their own TreeNode, removed ones included
	 */
	public Map<String, TreeNodeStatus> getStartingUrls() {
		return Map.copyOf(startingUrls);
	}

	/**
	 * @return <code>true</code> if url changes are queued that have not been applied yet
	 */
	public boolean hasPendingUrlChanges() {
		return !pendingUrlChanges.isEmpty();
	}

	/**
	 * Applies the queued url changes. Must be called on the crawl thread.
	 */
	public void applyPendingUrlChanges() {
		if (pendingUrlChanges.isEmpty()) {
			return;
		}
		UrlChange urlChange;
		while ((urlChange = pendingUrlChanges.poll()) != null) {
			switch (urlChange.type()) {
				case ADD -> applyAddUrl(urlChange.treeNodeUrl());
				case REMOVE -> applyRemoveUrl(urlChange.treeNodeUrl());
			}
		}
		treeNodeRecordRepository.resetContext();
	}

	private void applyAddUrl(String treeNodeUrl) {
		final Optional<TreeNodeRecord> existingRecord = treeNodeRecordRepository.getTreeNodeRecordById(treeNodeUrl);
		if (existingRecord.isEmpty()) {
			saveTreeNodeRecord(TreeNodeRecord.startingNode(treeNodeUrl));
			log.info("Starting url {} added", treeNodeUrl);
			return;
		}
		final TreeNodeRecord treeNodeRecord = existingRecord.get();
		if (treeNodeRecord.isStartingNode()) {
			if (treeNodeRecord.getTreeNodeStatus() == TreeNodeStatus.REMOVED) {
				treeNodeRecordRepository.getTreeNodeRecordsByOrigin(treeNodeUrl).forEach(discoveredRecord -> {
					discoveredRecord.markNotVisited();
					saveTreeNodeRecord(discoveredRecord);
				});
				log.info("Removed starting url {} added again", treeNodeUrl);
			} else {
				log.info("Starting url {} is already present", treeNodeUrl);
			}
			return;
		}
		if (treeNodeRecord.getTreeNodeStatus() == TreeNodeStatus.REMOVED) {
			treeNodeRecord.markNotVisited();
		}
		treeNodeRecord.markAsStartingNode();
		saveTreeNodeRecord(treeNodeRecord);
		log.info("Already discovered TreeNode {} is now a starting url", treeNodeUrl);
	}

	private void applyRemoveUrl(String treeNodeUrl) {
		final boolean isStartingUrl = treeNodeRecordRepository.getTreeNodeRecordById(treeNodeUrl)
				.map(TreeNodeRecord::isStartingNode)
				.orElse(false);
		if (!isStartingUrl) {
			log.warn("Url {} cannot be removed: it is not a starting url", treeNodeUrl);
			return;
		}
		final List<TreeNodeRecord> recordsToRemove = treeNodeRecordRepository.getTreeNodeRecordsByOrigin(treeNodeUrl);
		recordsToRemove.forEach(treeNodeRecord -> {
			treeNodeRecord.markRemoved();
			saveTreeNodeRecord(treeNodeRecord);
		});
		log.info("Starting url {} removed, together with {} TreeNode(s) discovered from it",
				treeNodeUrl, recordsToRemove.size() - 1);
	}

	private void processTreeNode() {
		TreeNodeRecord treeNodeRecord = getNextTreeNode();

		if (TreeNodeStatus.IMMUTABLE_WITH_UNPROCESSED_MEMBERS.equals(treeNodeRecord.getTreeNodeStatus())) {
			treeNodeRecord.markImmutableWithoutUnprocessedMembers();
			saveTreeNodeRecord(treeNodeRecord);
		} else {
			if (!waitUntilNextVisit(treeNodeRecord)) {
				// url changes are pending: the record is left untouched and is selected again once they are applied
				return;
			}
			try {
				TreeNodeResponse treeNodeResponse = treeNodeFetcher
						.fetchTreeNode(ldesMetaData.createRequest(treeNodeRecord.getTreeNodeUrl()));
				treeNodeRecord.updateStatus(treeNodeResponse.getMutabilityStatus());
				saveNewRelations(treeNodeResponse, treeNodeRecord);
				List<TreeMember> newMembers = getNewMembersFromResponse(treeNodeResponse, treeNodeRecord);
				saveNewMembers(newMembers);
				treeNodeRecord.addToReceived(newMembers.stream().map(TreeMember::getMemberId).toList());
				saveTreeNodeRecord(treeNodeRecord);
				treeNodeRecordRepository.resetContext();
			} catch (HttpRequestException e) {
				saveTreeNodeRecord(treeNodeRecord);
				throw e;
			}

		}
	}

	private void saveTreeNodeRecord(TreeNodeRecord treeNodeRecord) {
		treeNodeRecordRepository.saveTreeNodeRecord(treeNodeRecord);
		if (treeNodeRecord.isStartingNode()) {
			startingUrls.put(treeNodeRecord.getTreeNodeUrl(), treeNodeRecord.getTreeNodeStatus());
		}
	}

	private void saveNewMembers(List<TreeMember> newMembers) {
		memberRepository.saveTreeMembers(newMembers
				.stream()
				.map(treeMember -> new MemberRecord(treeMember.getMemberId(), treeMember.getModel(), treeMember.getCreatedAt())));
	}

	private static List<TreeMember> getNewMembersFromResponse(TreeNodeResponse treeNodeResponse, TreeNodeRecord treeNodeRecord) {
		return treeNodeResponse
				.getMembers()
				.stream()
				.filter(member -> !treeNodeRecord.hasReceived(member.getMemberId()))
				.toList();
	}

	/**
	 * Saves the relations that are not known yet. They inherit the origin of the TreeNode they were discovered from.
	 */
	private void saveNewRelations(TreeNodeResponse treeNodeResponse, TreeNodeRecord parent) {
		treeNodeResponse.getRelations()
				.stream()
				.filter(treeNodeId -> !treeNodeRecordRepository.existsById(treeNodeId))
				.map(treeNodeId -> new TreeNodeRecord(treeNodeId, parent.getOrigin()))
				.forEach(treeNodeRecordRepository::saveTreeNodeRecord);
	}

	private TreeNodeRecord getNextTreeNode() {
		TreeNodeRecord treeNodeRecord = treeNodeRecordRepository
				.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.IMMUTABLE_WITH_UNPROCESSED_MEMBERS)
				.or(() -> treeNodeRecordRepository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.NOT_VISITED))
				.or(() -> treeNodeRecordRepository.getTreeNodeRecordWithStatusAndEarliestNextVisit(TreeNodeStatus.MUTABLE_AND_ACTIVE))
				.orElseThrow(() -> {
					clientStatusConsumer.accept(COMPLETED);
					return new EndOfLdesException("No fragments to mutable or new fragments to process -> LDES ends.");
				});

		TreeNodeStatus treeNodeStatus = Objects.requireNonNull(treeNodeRecord.getTreeNodeStatus());
		if (treeNodeStatus == TreeNodeStatus.IMMUTABLE_WITH_UNPROCESSED_MEMBERS ||
				treeNodeStatus == TreeNodeStatus.IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS ||
				treeNodeStatus == TreeNodeStatus.NOT_VISITED) {
			clientStatusConsumer.accept(REPLICATING);
		} else if (treeNodeStatus == TreeNodeStatus.MUTABLE_AND_ACTIVE) {
			clientStatusConsumer.accept(SYNCHRONISING);
		}

		return treeNodeRecord;
	}

	/**
	 * Sleeps until the TreeNode may be visited. It sleeps in slices, so queued url changes do not have to wait until
	 * the TreeNode may be visited.
	 *
	 * @return <code>true</code> if the TreeNode may be visited, <code>false</code> if the wait was cut short because
	 * url changes are pending
	 */
	private boolean waitUntilNextVisit(TreeNodeRecord treeNodeRecord) {
		try {
			LocalDateTime earliestNextVisit = treeNodeRecord.getEarliestNextVisit();
			while (earliestNextVisit.isAfter(LocalDateTime.now())) {
				if (hasPendingUrlChanges()) {
					return false;
				}
				long remaining = LocalDateTime.now().until(earliestNextVisit, ChronoUnit.MILLIS);
				sleep(Math.clamp(remaining, 0, URL_CHANGES_POLL_INTERVAL.toMillis()));
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return true;
	}

	private void initializeTreeNodeRecordRepository() {
		ldesMetaData.getStartingNodeUrls()
				.stream()
				.map(startingNode -> new StartingTreeNodeSupplier(requestExecutor)
						.getStart(startingNode, ldesMetaData.getLang()))
				.map(start -> TreeNodeRecord.startingNode(start.getStartingNodeUrl()))
				.forEach(treeNodeRecordRepository::saveTreeNodeRecord);
	}

	private void removeLastMember() {
		if (memberRecord != null) {
			memberRepository.deleteMember(memberRecord);
			memberRecord = null;
		}
	}

	public void destroyState() {
		memberRepository.destroyState();
		treeNodeRecordRepository.destroyState();
	}

	private enum UrlChangeType {ADD, REMOVE}

	private record UrlChange(String treeNodeUrl, UrlChangeType type) {
	}
}
