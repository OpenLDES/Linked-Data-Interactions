package ldes.client.treenodesupplier;

import com.github.tomakehurst.wiremock.WireMockServer;
import ldes.client.treenodesupplier.domain.entities.TreeNodeRecord;
import ldes.client.treenodesupplier.domain.valueobject.*;
import ldes.client.treenodesupplier.repository.TreeNodeRecordRepository;
import org.apache.jena.riot.Lang;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.openldes.ldi.HibernateUtil;
import org.openldes.ldi.requestexecutor.services.RequestExecutorFactory;
import org.openldes.ldi.sqlite.SqliteProperties;
import org.openldes.ldi.timestampextractor.TimestampFromCurrentTimeExtractor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static ldes.client.treenodesupplier.domain.valueobject.TreeNodeStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class TreeNodeProcessorDynamicUrlsTest {
	private static final String IMMUTABLE = "public, max-age=604800, immutable";
	private static final WireMockServer server = new WireMockServer(options().dynamicPort());

	private LdesClientRepositories repositories;
	private TreeNodeRecordRepository treeNodeRecordRepository;
	private TreeNodeProcessor processor;

	enum Strategy {MEMORY, SQLITE}

	@BeforeAll
	static void startServer() {
		server.start();
	}

	@AfterAll
	static void stopServer() {
		server.stop();
	}

	@BeforeEach
	void stubFragments() {
		server.resetAll();
		stubFragment("/bucket-a", IMMUTABLE, List.of("a1"), List.of("/bucket-a/page-2"));
		stubFragment("/bucket-a/page-2", "public, max-age=1", List.of("a2"), List.of());
		stubFragment("/bucket-b", IMMUTABLE, List.of("b1"), List.of());
		stubFragment("/bucket-c", IMMUTABLE, List.of("c1"), List.of("/bucket-a/page-2"));
	}

	@AfterEach
	void destroyState() {
		if (processor != null) {
			processor.destroyState();
		}
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_StartingUrlIsRemoved_then_ItAndTheTreeNodesDiscoveredFromItAreNotFetchedAnymore(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		assertThat(processor.getMember().getId()).isEqualTo(member("a1"));
		assertThat(processor.getMember().getId()).isEqualTo(member("a2"));

		processor.removeUrl(url("/bucket-a"));

		assertThatThrownBy(processor::getMember).isInstanceOf(EndOfLdesException.class);
		assertThat(treeNodeRecordRepository.existsByIdAndStatus(url("/bucket-a"), REMOVED)).isTrue();
		assertThat(treeNodeRecordRepository.existsByIdAndStatus(url("/bucket-a/page-2"), REMOVED)).isTrue();
		assertThat(processor.getStartingUrls()).isEqualTo(Map.of(url("/bucket-a"), REMOVED));
		assertThat(requestCount("/bucket-a/page-2")).isOne();
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_UrlIsAdded_then_ItIsCrawledAndListedAsStartingUrl(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();

		processor.addUrl(url("/bucket-b"));

		assertThat(processor.getMember().getId()).isEqualTo(member("b1"));
		assertThat(processor.getStartingUrls())
				.containsEntry(url("/bucket-a"), IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS)
				.containsEntry(url("/bucket-b"), IMMUTABLE_WITH_UNPROCESSED_MEMBERS);
		assertThat(treeNodeRecordRepository.getTreeNodeRecordById(url("/bucket-b")))
				.map(TreeNodeRecord::getOrigin)
				.contains(url("/bucket-b"));
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_UrlIsAddedWhileWaitingForAMutableFragment_then_ItIsCrawledWithoutWaitingForTheFragment(Strategy strategy) throws Exception {
		stubFragment("/bucket-a/page-2", "public, max-age=60", List.of("a2"), List.of());
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();

		final CompletableFuture<SuppliedMember> nextMember = CompletableFuture.supplyAsync(processor::getMember);
		TimeUnit.MILLISECONDS.sleep(500);
		processor.addUrl(url("/bucket-b"));

		assertThat(nextMember.get(5, TimeUnit.SECONDS).getId()).isEqualTo(member("b1"));
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_RelationPointsToARemovedTreeNode_then_ItIsNotFollowed(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();
		processor.removeUrl(url("/bucket-a"));

		processor.addUrl(url("/bucket-c"));

		assertThat(processor.getMember().getId()).isEqualTo(member("c1"));
		assertThatThrownBy(processor::getMember).isInstanceOf(EndOfLdesException.class);
		assertThat(requestCount("/bucket-a/page-2")).isOne();
		assertThat(treeNodeRecordRepository.getTreeNodeRecordById(url("/bucket-a/page-2")))
				.map(TreeNodeRecord::getOrigin)
				.contains(url("/bucket-a"));
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_RemovedUrlIsAddedAgain_then_ItAndItsDiscoveredTreeNodesAreCrawledAgain(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();
		processor.removeUrl(url("/bucket-a"));
		assertThatThrownBy(processor::getMember).isInstanceOf(EndOfLdesException.class);

		processor.addUrl(url("/bucket-a"));

		assertThat(List.of(processor.getMember().getId(), processor.getMember().getId()))
				.containsExactlyInAnyOrder(member("a1"), member("a2"));
		assertThat(requestCount("/bucket-a/page-2")).isEqualTo(2);
		assertThat(processor.getStartingUrls().get(url("/bucket-a")))
				.isIn(IMMUTABLE_WITH_UNPROCESSED_MEMBERS, IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS);
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_DiscoveredTreeNodeIsAdded_then_ItBecomesAStartingUrl(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();

		processor.addUrl(url("/bucket-a/page-2"));
		processor.applyPendingUrlChanges();

		assertThat(processor.getStartingUrls()).containsEntry(url("/bucket-a/page-2"), MUTABLE_AND_ACTIVE);

		processor.removeUrl(url("/bucket-a"));
		processor.applyPendingUrlChanges();

		assertThat(treeNodeRecordRepository.existsByIdAndStatus(url("/bucket-a"), REMOVED)).isTrue();
		assertThat(treeNodeRecordRepository.existsByIdAndStatus(url("/bucket-a/page-2"), MUTABLE_AND_ACTIVE)).isTrue();
	}

	@ParameterizedTest
	@EnumSource(Strategy.class)
	void when_UrlThatIsNotAStartingUrlIsRemoved_then_NothingChanges(Strategy strategy) {
		startProcessor(strategy, "/bucket-a");
		processor.getMember();
		processor.getMember();

		processor.removeUrl(url("/bucket-a/page-2"));
		processor.removeUrl(url("/unknown"));
		processor.applyPendingUrlChanges();

		assertThat(treeNodeRecordRepository.existsByIdAndStatus(url("/bucket-a/page-2"), MUTABLE_AND_ACTIVE)).isTrue();
		assertThat(treeNodeRecordRepository.existsById(url("/unknown"))).isFalse();
		assertThat(processor.hasPendingUrlChanges()).isFalse();
	}

	@SuppressWarnings("unchecked")
	private void startProcessor(Strategy strategy, String startingUrl) {
		repositories = switch (strategy) {
			case MEMORY -> LdesClientRepositories.memoryBased();
			case SQLITE -> LdesClientRepositories.sqlBased(HibernateUtil.createEntityManagerFromProperties(
					new SqliteProperties("target", UUID.randomUUID().toString(), false).getProperties()));
		};
		treeNodeRecordRepository = repositories.treeNodeRecordRepository();
		processor = new TreeNodeProcessor(new LdesMetaData(List.of(url(startingUrl)), Lang.TURTLE), repositories,
				new RequestExecutorFactory(false).createNoAuthExecutor(), new TimestampFromCurrentTimeExtractor(),
				mock(Consumer.class));
		processor.init();
	}

	private void stubFragment(String path, String cacheControl, List<String> members, List<String> relations) {
		final StringBuilder body = new StringBuilder("""
				@prefix tree: <https://w3id.org/tree#> .
				@prefix terms: <http://purl.org/dc/terms/> .
				@prefix schema: <http://schema.org/> .
				<%s> a tree:Node ; terms:isPartOf <%s> .
				""".formatted(url(path), url("/ldes")));
		relations.forEach(relation -> body.append("<%s> tree:relation [ a tree:Relation ; tree:node <%s> ] .%n"
				.formatted(url(path), url(relation))));
		members.forEach(memberId -> body.append("<%s> tree:member <%s> .%n<%s> a schema:Person ; schema:name \"%s\" .%n"
				.formatted(url("/ldes"), member(memberId), member(memberId), memberId)));
		server.stubFor(get(urlEqualTo(path)).willReturn(aResponse()
				.withStatus(200)
				.withHeader("Content-Type", "text/turtle")
				.withHeader("Cache-Control", cacheControl)
				.withBody(body.toString())));
	}

	private int requestCount(String path) {
		return server.countRequestsMatching(getRequestedFor(urlEqualTo(path)).build()).getCount();
	}

	private static String url(String path) {
		return server.baseUrl() + path;
	}

	private static String member(String id) {
		return url("/members/" + id);
	}
}
