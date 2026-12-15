package org.openldes.ldio.management.urls;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

/**
 * Lists, adds and removes the starting urls of a running LDES Client pipeline with <code>dynamic-urls</code> enabled
 */
@RestController
@Tag(name = "LDES Client Urls")
@RequestMapping("/admin/api/v1/pipeline/{pipeline}/ldes-client/urls")
public class LdesClientUrlController {
	private final LdesClientUrlRegistry registry;

	public LdesClientUrlController(LdesClientUrlRegistry registry) {
		this.registry = registry;
	}

	@GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "List the starting urls of a running LDES Client pipeline, with the status of each url.")
	@ApiResponse(responseCode = "200", description = "The starting urls, removed ones included.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, array = @ArraySchema(schema = @Schema(implementation = LdesClientUrlTo.class)))
	})
	@ApiResponse(responseCode = "404", description = "No running LDES Client pipeline with dynamic-urls enabled exists by that name", content = @Content)
	public ResponseEntity<List<LdesClientUrlTo>> getUrls(@PathVariable("pipeline") String pipeline) {
		return registry.get(pipeline)
				.map(urls -> ResponseEntity.ok(urls.getUrls()))
				.orElse(ResponseEntity.notFound().build());
	}

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@Operation(summary = "Add a starting url to a running LDES Client pipeline.",
			description = "The url is resolved to its starting TreeNode first. If it resolves, it is queued and applied before the client fetches its next fragment.")
	@ApiResponse(responseCode = "202", description = "The resolved url is queued to be added.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = LdesClientUrlTo.class))
	})
	@ApiResponse(responseCode = "200", description = "The resolved url is already an active starting url. Nothing changed.", content = {
			@Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = LdesClientUrlTo.class))
	})
	@ApiResponse(responseCode = "400", description = "The url is missing or is not an absolute http(s) url.", content = @Content)
	@ApiResponse(responseCode = "404", description = "No running LDES Client pipeline with dynamic-urls enabled exists by that name", content = @Content)
	@ApiResponse(responseCode = "422", description = "The url could not be resolved to a TreeNode within url-check-timeout.", content = @Content)
	public ResponseEntity<Object> addUrl(@PathVariable("pipeline") String pipeline, @RequestBody AddUrlRequest request) {
		final var ldesClientUrls = registry.get(pipeline);
		if (ldesClientUrls.isEmpty()) {
			return ResponseEntity.notFound().build();
		}
		final String url = request == null ? null : request.url();
		if (!isAbsoluteHttpUrl(url)) {
			return problem(HttpStatus.BAD_REQUEST, "The body must contain an absolute http or https url, e.g. {\"url\": \"https://example.org/ldes\"}");
		}
		try {
			final LdesClientUrls.AddUrlResult result = ldesClientUrls.get().addUrl(url);
			return ResponseEntity
					.status(result.alreadyPresent() ? HttpStatus.OK : HttpStatus.ACCEPTED)
					.body(result.url());
		} catch (UnresolvableUrlException e) {
			return problem(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
		}
	}

	@DeleteMapping
	@Operation(summary = "Remove a starting url from a running LDES Client pipeline.",
			description = "The url and every TreeNode discovered from it are not fetched anymore. Members that were already fetched are still processed.")
	@ApiResponse(responseCode = "202", description = "The url is queued to be removed.", content = @Content)
	@ApiResponse(responseCode = "200", description = "The url was already removed. Nothing changed.", content = @Content)
	@ApiResponse(responseCode = "404", description = "No running LDES Client pipeline with dynamic-urls enabled exists by that name, or the url is not one of its starting urls", content = @Content)
	public ResponseEntity<Object> removeUrl(@PathVariable("pipeline") String pipeline,
	                                        @Parameter(description = "A starting url, exactly as listed by the GET endpoint")
	                                        @RequestParam("url") String url) {
		return registry.get(pipeline)
				.map(urls -> switch (urls.removeUrl(url)) {
					case QUEUED -> ResponseEntity.accepted().build();
					case ALREADY_REMOVED -> ResponseEntity.ok().build();
					case NOT_FOUND -> problem(HttpStatus.NOT_FOUND, "Url %s is not a starting url of pipeline %s".formatted(url, pipeline));
				})
				.orElse(ResponseEntity.notFound().build());
	}

	private static ResponseEntity<Object> problem(HttpStatus status, String detail) {
		return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
	}

	private static boolean isAbsoluteHttpUrl(String url) {
		if (url == null || url.isBlank()) {
			return false;
		}
		try {
			final URI uri = new URI(url);
			return uri.isAbsolute() && uri.getHost() != null
					&& ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
		} catch (URISyntaxException e) {
			return false;
		}
	}

	public record AddUrlRequest(@Schema(example = "https://example.org/ldes?bucket=2026-12") String url) {
	}
}
