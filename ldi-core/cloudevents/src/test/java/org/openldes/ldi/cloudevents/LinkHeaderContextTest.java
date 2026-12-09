package org.openldes.ldi.cloudevents;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LinkHeaderContextTest {

	private static final String URL = "https://h.example/feed?pagina=1";

	@Test
	void absolute_context_link() {
		var header = "<https://w3id.org/cloudevents/context.jsonld>; rel=\"http://www.w3.org/ns/json-ld#context\"; type=\"application/ld+json\"";
		assertThat(LinkHeaderContext.contextIri(List.of(header), URL))
				.isEqualTo(Optional.of("https://w3id.org/cloudevents/context.jsonld"));
	}

	@Test
	void relative_target_is_resolved_against_request_url() {
		var header = "</ctx.jsonld>; rel=\"http://www.w3.org/ns/json-ld#context\"";
		assertThat(LinkHeaderContext.contextIri(List.of(header), URL))
				.contains("https://h.example/ctx.jsonld");
	}

	@Test
	void unquoted_and_case_insensitive_rel() {
		var header = "<https://x.example/c.jsonld>; REL=http://www.w3.org/ns/json-ld#context";
		assertThat(LinkHeaderContext.contextIri(List.of(header), URL)).contains("https://x.example/c.jsonld");
	}

	@Test
	void context_link_second_in_one_header_value() {
		var header = "<https://h.example/feed?pagina=2>; rel=\"next\", <https://x.example/c.jsonld>; rel=\"http://www.w3.org/ns/json-ld#context\"";
		assertThat(LinkHeaderContext.contextIri(List.of(header), URL)).contains("https://x.example/c.jsonld");
	}

	@Test
	void only_next_link_gives_empty() {
		assertThat(LinkHeaderContext.contextIri(List.of("<https://h.example/feed?pagina=2>; rel=\"next\""), URL)).isEmpty();
	}

	@Test
	void no_header_gives_empty() {
		assertThat(LinkHeaderContext.contextIri(List.of(), URL)).isEmpty();
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"file:///etc/passwd", "jar:file:/x!/y", "ftp://h.example/c", "http://bad host/c"})
	void non_http_or_malformed_targets_give_empty(String target) {
		var header = "<" + target + ">; rel=\"http://www.w3.org/ns/json-ld#context\"";
		assertThat(LinkHeaderContext.contextIri(List.of(header), URL)).isEmpty();
	}
}
