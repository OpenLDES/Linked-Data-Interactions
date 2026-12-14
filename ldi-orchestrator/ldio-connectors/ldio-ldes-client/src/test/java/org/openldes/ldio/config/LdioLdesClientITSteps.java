package org.openldes.ldio.config;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldio.LdioLdesClientPropertyKeys;
import org.openldes.ldio.management.status.ClientStatusService;
import org.openldes.ldio.management.urls.LdesClientUrlRegistry;
import org.openldes.ldio.management.urls.LdesClientUrlTo;
import org.openldes.ldio.management.urls.LdesClientUrls;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import com.github.tomakehurst.wiremock.WireMockServer;
import io.cucumber.java.BeforeAll;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import ldes.client.treenodesupplier.domain.valueobject.ClientStatus;
import org.apache.jena.rdf.model.Model;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.openldes.ldio.LdioLdesClient.NAME;
import static org.openldes.ldio.LdioLdesClientPropertyKeys.URLS;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

public class LdioLdesClientITSteps extends LdesClientInIT {
	private static final WireMockServer wireMockServer = new WireMockServer(options().port(10101));
	private final String pipelineName = "pipelineName";
	private final ApplicationEventPublisher applicationEventPublisher = applicationEventPublisher();
	private final Map<String, String> componentPropsMap = new HashMap<>();
	private final List<Model> members = new ArrayList<>();
	private final ClientStatusService statusService = mock(ClientStatusService.class);
	private final LdesClientUrlRegistry urlRegistry = new LdesClientUrlRegistry();

	@BeforeAll
	public static void before_all() {
		wireMockServer.start();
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

	@When("^I start an ldes-ldio-in component")
	public void iStartAnLdesLdioInComponentWithUrl() {
		members.clear();
		ComponentExecutor componentExecutor = members::add;

		var props = new ComponentProperties(pipelineName, NAME, componentPropsMap);
		var ldioInputConfigurator = new LdioLdesClientAutoConfig().ldioConfigurator(statusService, null, urlRegistry);
		ldioInputConfigurator.configure(null, componentExecutor, applicationEventPublisher, props);
	}

	@Then("All {int} members from the stream are passed to the pipeline")
	public void allMembersFromTheStreamArePassedToThePipeline(int memberCount) {
		await().atMost(Duration.ofMinutes(2)).until(() -> members.size() == memberCount);
	}

	@And("I want to add the following properties")
	public void iWantToConfigureTheFollowingProperties(Map<String, String> properties) {
		this.componentPropsMap.putAll(properties);
	}

	@When("I add the url {string} to the running client")
	public void iAddTheUrlToTheRunningClient(String url) {
		final var result = runningClientUrls().addUrl(wireMockServer.baseUrl() + url);
		assertThat(result.url().url()).isEqualTo(wireMockServer.baseUrl() + url);
	}

	@When("I remove the url {string} from the running client")
	public void iRemoveTheUrlFromTheRunningClient(String url) {
		assertThat(runningClientUrls().removeUrl(wireMockServer.baseUrl() + url))
				.isEqualTo(LdesClientUrls.RemoveUrlResult.QUEUED);
	}

	@Then("The url {string} is being polled")
	public void theUrlIsBeingPolled(String url) {
		final int requestCount = countRequests(url);
		await().atMost(Duration.ofSeconds(10)).until(() -> countRequests(url) > requestCount + 1);
	}

	@Then("The url {string} is not polled anymore")
	public void theUrlIsNotPolledAnymore(String url) {
		// the change is applied within about a second: after that, the count must stay the same
		await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> true);
		final int requestCount = countRequests(url);
		await().pollDelay(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(5))
				.untilAsserted(() -> assertThat(countRequests(url)).isEqualTo(requestCount));
	}

	@And("The running client lists the following urls")
	public void theRunningClientListsTheFollowingUrls(Map<String, String> expectedUrls) {
		final List<LdesClientUrlTo> expected = expectedUrls.entrySet().stream()
				.map(entry -> new LdesClientUrlTo(wireMockServer.baseUrl() + entry.getKey(), entry.getValue()))
				.toList();
		await().atMost(Duration.ofSeconds(10))
				.untilAsserted(() -> assertThat(runningClientUrls().getUrls()).containsExactlyInAnyOrderElementsOf(expected));
	}

	private LdesClientUrls runningClientUrls() {
		return urlRegistry.get(pipelineName).orElseThrow();
	}

	private int countRequests(String url) {
		return wireMockServer.countRequestsMatching(getRequestedFor(urlEqualTo(url)).build()).getCount();
	}

	@And("I expect {int} REPLICATING, {int} SYNCHRONISING and {int} COMPLETED updates")
	public void iExpectREPLICATINGSYNCHRONISINGAndCOMPLETEDUpdates(int replicatingTimes, int synchronisingTimes, int completedTimes) {
		verify(statusService, times(replicatingTimes)).updateStatus(pipelineName, ClientStatus.REPLICATING);
		verify(statusService, times(synchronisingTimes)).updateStatus(pipelineName, ClientStatus.SYNCHRONISING);
		verify(statusService, times(completedTimes)).updateStatus(pipelineName, ClientStatus.COMPLETED);
	}
}
