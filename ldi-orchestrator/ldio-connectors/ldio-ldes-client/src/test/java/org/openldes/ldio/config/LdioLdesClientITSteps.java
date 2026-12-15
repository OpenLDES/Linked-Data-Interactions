package org.openldes.ldio.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.cucumber.java.After;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import ldes.client.treenodesupplier.domain.valueobject.ClientStatus;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.LdioLdesClientPropertyKeys;
import org.openldes.ldio.management.status.ClientStatusService;
import org.openldes.ldio.management.urls.LdesClientUrlController;
import org.openldes.ldio.management.urls.LdesClientUrlRegistry;
import org.openldes.ldio.management.urls.LdesClientUrlTo;
import org.openldes.ldio.pipeline.creation.LdioInput;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.status.PipelineStatusTrigger;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.DriverManager;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static org.openldes.ldio.LdioLdesClient.NAME;
import static org.openldes.ldio.LdioLdesClientPropertyKeys.URLS;
import static org.openldes.ldio.pipeline.persistence.PersistenceProperties.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

public class LdioLdesClientITSteps extends LdesClientInIT {
	private static final WireMockServer wireMockServer = new WireMockServer(options().port(10101));
	private static final String URLS_ENDPOINT = "/admin/api/v1/pipeline/{pipeline}/ldes-client/urls";
	private static PostgreSQLContainer<?> postgreSQLContainer;

	// every scenario gets its own pipeline, so the state of earlier scenarios is never reused
	private final String pipelineName = "pipeline" + UUID.randomUUID().toString().replace("-", "");
	private final ApplicationEventPublisher applicationEventPublisher = applicationEventPublisher();
	private final Map<String, String> componentPropsMap = new HashMap<>();
	private final List<Model> members = new CopyOnWriteArrayList<>();
	private final ClientStatusService statusService = mock(ClientStatusService.class);
	private final LdesClientUrlRegistry urlRegistry = new LdesClientUrlRegistry();
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new LdesClientUrlController(urlRegistry)).build();
	private final ObjectMapper objectMapper = new ObjectMapper();
	private LdioInput runningClient;
	private MvcResult lastResponse;
	private boolean halted = false;

	@BeforeAll
	public static void before_all() {
		wireMockServer.start();
	}

	/**
	 * Removes the urls of a dynamic client, so it stops fetching and does not disturb the request counts of the next
	 * scenarios
	 */
	@After
	public void stopFetching() {
		urlRegistry.get(pipelineName).ifPresent(urls -> urls.getUrls().forEach(url -> urls.removeUrl(url.url())));
		// only resume a halted client: resuming a client that is busy fetching blocks until it is idle
		if (halted) {
			iResumeTheRunningClient();
		}
	}

	@Given("I want to follow the following LDES")
	public void iWantToFollowTheFollowingLDES(List<String> urls) {
		AtomicInteger counter = new AtomicInteger();

		urls.forEach(url -> {
			String key = "%s.%d".formatted(URLS, counter.getAndIncrement());
			componentPropsMap.put(key, wireMockServer.baseUrl() + url);
		});
	}

	@And("I configure this to be of RDF format {string}")
	public void iConfigureThisToBeOfRDFFormat(String contentType) {
		componentPropsMap.put(LdioLdesClientPropertyKeys.SOURCE_FORMAT, contentType);
	}

	@And("The client state is stored in {string}")
	public void theClientStateIsStoredIn(String state) throws Exception {
		componentPropsMap.put(STATE, state);
		switch (state) {
			case "sqlite" -> componentPropsMap.put(SQLITE_DIRECTORY, "target");
			case "postgres" -> {
				final String database = createPostgresDatabase();
				componentPropsMap.put(POSTGRES_URL, "jdbc:postgresql://%s:%d/%s".formatted(postgreSQLContainer.getHost(),
						postgreSQLContainer.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), database));
				componentPropsMap.put(POSTGRES_USERNAME, postgreSQLContainer.getUsername());
				componentPropsMap.put(POSTGRES_PASSWORD, postgreSQLContainer.getPassword());
			}
			default -> {
				// memory needs no extra config
			}
		}
	}

	@When("^I start an ldes-ldio-in component")
	public void iStartAnLdesLdioInComponentWithUrl() {
		members.clear();
		ComponentExecutor componentExecutor = members::add;

		var props = new ComponentProperties(pipelineName, NAME, componentPropsMap);
		var ldioInputConfigurator = new LdioLdesClientAutoConfig().ldioConfigurator(statusService, null, urlRegistry);
		runningClient = ldioInputConfigurator.configure(null, componentExecutor, applicationEventPublisher, props);
	}

	@When("I restart the ldes-ldio-in component")
	public void iRestartTheLdesLdioInComponent() {
		// the first client is idle; halting it makes sure it does not touch the shared state anymore
		runningClient.updateStatus(PipelineStatusTrigger.HALT);
		iStartAnLdesLdioInComponentWithUrl();
	}

	@When("I halt the running client")
	public void iHaltTheRunningClient() {
		runningClient.updateStatus(PipelineStatusTrigger.HALT);
		halted = true;
		// an idle client checks for work every second: give it the time to reach the pause
		await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).until(() -> true);
	}

	@When("I resume the running client")
	public void iResumeTheRunningClient() {
		runningClient.updateStatus(PipelineStatusTrigger.RESUME);
		halted = false;
	}

	@Then("All {int} members from the stream are passed to the pipeline")
	public void allMembersFromTheStreamArePassedToThePipeline(int memberCount) {
		await().atMost(Duration.ofMinutes(2)).until(() -> members.size() == memberCount);
	}

	@Then("Still {int} members are passed to the pipeline after {int} seconds")
	public void stillMembersArePassedToThePipelineAfterSeconds(int memberCount, int seconds) {
		await().pollDelay(Duration.ofSeconds(seconds)).atMost(Duration.ofSeconds(seconds + 1L))
				.untilAsserted(() -> assertThat(members).hasSize(memberCount));
	}

	@And("I want to add the following properties")
	public void iWantToConfigureTheFollowingProperties(Map<String, String> properties) {
		this.componentPropsMap.putAll(properties);
	}

	@When("I add the url {string} to the running client")
	public void iAddTheUrlToTheRunningClient(String url) throws Exception {
		iPostTheUrlToPipeline(url, pipelineName);
		assertThat(lastResponse.getResponse().getStatus()).isEqualTo(202);
		assertThat(responseBody(new TypeReference<LdesClientUrlTo>() {}))
				.isEqualTo(new LdesClientUrlTo(wireMockServer.baseUrl() + url, LdesClientUrlTo.PENDING));
	}

	@When("I remove the url {string} from the running client")
	public void iRemoveTheUrlFromTheRunningClient(String url) throws Exception {
		iDeleteTheUrl(url);
		assertThat(lastResponse.getResponse().getStatus()).isEqualTo(202);
	}

	@When("I post the url {string} to the running client")
	public void iPostTheUrlToTheRunningClient(String url) throws Exception {
		iPostTheUrlToPipeline(url, pipelineName);
	}

	@When("I post the url {string} to pipeline {string}")
	public void iPostTheUrlToPipeline(String url, String pipeline) throws Exception {
		final String absoluteUrl = url.startsWith("/") ? wireMockServer.baseUrl() + url : url;
		lastResponse = mockMvc.perform(post(URLS_ENDPOINT, pipeline)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(Map.of("url", absoluteUrl))))
				.andReturn();
	}

	@When("I delete the url {string} from the running client")
	public void iDeleteTheUrl(String url) throws Exception {
		lastResponse = mockMvc.perform(delete(URLS_ENDPOINT, pipelineName).param("url", wireMockServer.baseUrl() + url))
				.andReturn();
	}

	@Then("The response status is {int}")
	public void theResponseStatusIs(int status) {
		assertThat(lastResponse.getResponse().getStatus()).isEqualTo(status);
	}

	@Then("The url {string} is being polled")
	public void theUrlIsBeingPolled(String url) {
		final int requestCount = countRequests(url);
		await().atMost(Duration.ofSeconds(10)).until(() -> countRequests(url) > requestCount + 1);
	}

	@Then("The url {string} is not polled anymore")
	public void theUrlIsNotPolledAnymore(String url) {
		// a change is applied within about a second: after that, the count must stay the same
		await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).until(() -> true);
		final int requestCount = countRequests(url);
		await().pollDelay(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(4))
				.untilAsserted(() -> assertThat(countRequests(url)).isEqualTo(requestCount));
	}

	@And("The running client lists the following urls")
	public void theRunningClientListsTheFollowingUrls(Map<String, String> expectedUrls) {
		final List<LdesClientUrlTo> expected = expectedUrls.entrySet().stream()
				.map(entry -> new LdesClientUrlTo(wireMockServer.baseUrl() + entry.getKey(), entry.getValue()))
				.toList();
		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
			lastResponse = mockMvc.perform(get(URLS_ENDPOINT, pipelineName)).andReturn();
			assertThat(lastResponse.getResponse().getStatus()).isEqualTo(200);
			assertThat(responseBody(new TypeReference<List<LdesClientUrlTo>>() {}))
					.containsExactlyInAnyOrderElementsOf(expected);
		});
	}

	@And("I expect {int} REPLICATING, {int} SYNCHRONISING and {int} COMPLETED updates")
	public void iExpectREPLICATINGSYNCHRONISINGAndCOMPLETEDUpdates(int replicatingTimes, int synchronisingTimes, int completedTimes) {
		verify(statusService, times(replicatingTimes)).updateStatus(pipelineName, ClientStatus.REPLICATING);
		verify(statusService, times(synchronisingTimes)).updateStatus(pipelineName, ClientStatus.SYNCHRONISING);
		verify(statusService, times(completedTimes)).updateStatus(pipelineName, ClientStatus.COMPLETED);
	}

	private <T> T responseBody(TypeReference<T> type) throws Exception {
		return objectMapper.readValue(lastResponse.getResponse().getContentAsString(), type);
	}

	private int countRequests(String url) {
		return wireMockServer.countRequestsMatching(getRequestedFor(urlEqualTo(url)).build()).getCount();
	}

	/**
	 * One Postgres container is shared by all scenarios; every scenario gets its own database
	 */
	private String createPostgresDatabase() throws Exception {
		synchronized (LdioLdesClientITSteps.class) {
			if (postgreSQLContainer == null) {
				postgreSQLContainer = new PostgreSQLContainer<>("postgres:11.1")
						.withDatabaseName("ldes-client-it")
						.withUsername("sa")
						.withPassword("sa");
				postgreSQLContainer.start();
			}
		}
		final String database = pipelineName.toLowerCase(Locale.ROOT);
		try (var connection = DriverManager.getConnection(postgreSQLContainer.getJdbcUrl(),
				postgreSQLContainer.getUsername(), postgreSQLContainer.getPassword());
		     var statement = connection.createStatement()) {
			statement.execute("CREATE DATABASE " + database);
		}
		return database;
	}
}
