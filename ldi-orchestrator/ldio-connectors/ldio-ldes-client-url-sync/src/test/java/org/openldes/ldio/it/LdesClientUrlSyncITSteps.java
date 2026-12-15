package org.openldes.ldio.it;

import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Resource;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.LdioLdesClient;
import org.openldes.ldio.LdioLdesClientUrlSync;
import org.openldes.ldio.config.LdioLdesClientAutoConfig;
import org.openldes.ldio.config.LdioLdesClientUrlSyncAutoConfig;
import org.openldes.ldio.management.status.ClientStatusService;
import org.openldes.ldio.management.urls.LdesClientUrlController;
import org.openldes.ldio.management.urls.LdesClientUrlRegistry;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.status.PipelineStatusTrigger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static org.openldes.ldio.LdioLdesClientPropertyKeys.*;
import static org.openldes.ldio.config.LdioLdesClientUrlSyncAutoConfig.TARGET_BASE_URL;
import static org.openldes.ldio.config.LdioLdesClientUrlSyncAutoConfig.TARGET_PIPELINE;

/**
 * Runs two LDES Client pipelines in one JVM, against a data LDES and an access LDES that are hosted as static files:
 * <ul>
 *     <li>the target pipeline follows the data LDES with <code>dynamic-urls</code> enabled. It starts from a root
 *     fragment without members or relations, so it only reads the buckets that are granted;</li>
 *     <li>the access pipeline follows the access LDES and sends its grants to the target pipeline through
 *     Ldio:LdesClientUrlSync.</li>
 * </ul>
 * The admin API of the target pipeline is served over real HTTP, because the sync output makes real HTTP calls.
 */
public class LdesClientUrlSyncITSteps {
	/**
	 * The port the LDES files are hosted on: the IRIs in the files use it
	 */
	private static final int LDES_PORT = 10112;
	private static final String LDES_URL = "http://localhost:" + LDES_PORT;
	private static final int MEMBERS_PER_BUCKET = 2;

	private final LdesClientUrlRegistry urlRegistry = new LdesClientUrlRegistry();
	private final ApplicationEventPublisher applicationEventPublisher = mock(ApplicationEventPublisher.class);
	private final ClientStatusService clientStatusService = mock(ClientStatusService.class);
	private final String targetPipeline = uniquePipelineName("buckets");
	private final String accessPipeline = uniquePipelineName("access-sync");
	private final Set<String> targetMembers = ConcurrentHashMap.newKeySet();
	private final List<LdioInput> runningClients = new ArrayList<>();
	private Path hostedFiles;
	private StaticLdesHost ldesHost;
	private MockMvcHttpServer adminApi;

	@After
	public void tearDown() {
		runningClients.forEach(client -> client.updateStatus(PipelineStatusTrigger.HALT));
		if (adminApi != null) {
			adminApi.close();
		}
		if (ldesHost != null) {
			ldesHost.close();
		}
	}

	@Given("the LDES files in {string} are hosted")
	public void theLdesFilesAreHosted(String directory) throws IOException, URISyntaxException {
		// the files are copied, so appending to them does not change the test resources
		hostedFiles = Files.createTempDirectory("ldes-files");
		copyDirectory(Path.of(Objects.requireNonNull(getClass().getClassLoader().getResource(directory)).toURI()), hostedFiles);
		ldesHost = new StaticLdesHost(hostedFiles, LDES_PORT);
	}

	@And("a target LDES Client pipeline that starts from {string} with dynamic urls")
	public void aTargetLdesClientPipelineWithDynamicUrls(String path) throws IOException {
		adminApi = new MockMvcHttpServer(MockMvcBuilders.standaloneSetup(new LdesClientUrlController(urlRegistry)).build());
		startLdesClient(targetPipeline, Map.of(
				URLS, LDES_URL + path,
				DYNAMIC_URLS, "true",
				AWAIT_NEW_URLS, "true"), model -> targetMembers.addAll(subjectsUnder(model, LDES_URL + "/data/items/")));
	}

	@When("I start an access pipeline on {string} that syncs its grants to the target pipeline")
	public void iStartAnAccessPipelineThatSyncsItsGrantsToTheTargetPipeline(String path) {
		final LdiOutput urlSync = (LdiOutput) new LdioLdesClientUrlSyncAutoConfig.LdioLdesClientUrlSyncConfigurator()
				.configure(new ComponentProperties(accessPipeline, LdioLdesClientUrlSync.NAME, Map.of(
						TARGET_BASE_URL, adminApi.baseUrl(),
						TARGET_PIPELINE, targetPipeline)));
		startLdesClient(accessPipeline, Map.of(URLS, LDES_URL + path), urlSync::accept);
	}

	@When("I append {string} to {string}")
	public void iAppendTo(String resource, String path) throws IOException {
		try (var turtle = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(resource))) {
			ldesHost.append(path, new String(turtle.readAllBytes()));
		}
	}

	@Then("the target pipeline reads the members of buckets {string}")
	public void theTargetPipelineReadsTheMembersOfBuckets(String buckets) {
		final Set<String> expected = parseBuckets(buckets).stream()
				.flatMap(bucket -> membersOfBucket(bucket).stream())
				.collect(Collectors.toSet());
		await().atMost(Duration.ofSeconds(30))
				.untilAsserted(() -> assertThat(targetMembers).containsExactlyInAnyOrderElementsOf(expected));
	}

	@And("the target pipeline does not read buckets {string}")
	public void theTargetPipelineDoesNotReadBuckets(String buckets) {
		parseBuckets(buckets).forEach(bucket -> assertThat(ldesHost.requestCount("/data/bucket-%d.ttl".formatted(bucket)))
				.as("requests for bucket %d", bucket)
				.isZero());
	}

	private void startLdesClient(String pipelineName, Map<String, String> config, Consumer<Model> pipeline) {
		final Map<String, String> properties = new HashMap<>(config);
		properties.put(SOURCE_FORMAT, "text/turtle");
		final LdioInput client = new LdioLdesClientAutoConfig()
				.ldioConfigurator(clientStatusService, null, urlRegistry)
				.configure(null, pipeline::accept, applicationEventPublisher,
						new ComponentProperties(pipelineName, LdioLdesClient.NAME, properties));
		runningClients.add(client);
	}

	private static void copyDirectory(Path source, Path target) throws IOException {
		try (Stream<Path> files = Files.walk(source)) {
			for (Path file : files.toList()) {
				final Path copy = target.resolve(source.relativize(file).toString());
				if (Files.isDirectory(file)) {
					Files.createDirectories(copy);
				} else {
					Files.copy(file, copy);
				}
			}
		}
	}

	private static List<String> membersOfBucket(int bucket) {
		return java.util.stream.IntStream.rangeClosed(1, MEMBERS_PER_BUCKET)
				.mapToObj(i -> "%s/data/items/%d-%d".formatted(LDES_URL, bucket, i))
				.toList();
	}

	private static List<Integer> parseBuckets(String buckets) {
		return Arrays.stream(buckets.split(",")).map(String::trim).map(Integer::parseInt).toList();
	}

	private static Set<String> subjectsUnder(Model model, String prefix) {
		return model.listSubjects().toList().stream()
				.filter(Resource::isURIResource)
				.map(Resource::getURI)
				.filter(uri -> uri.startsWith(prefix))
				.collect(Collectors.toSet());
	}

	private static String uniquePipelineName(String name) {
		return name + "-" + UUID.randomUUID().toString().substring(0, 8);
	}
}
