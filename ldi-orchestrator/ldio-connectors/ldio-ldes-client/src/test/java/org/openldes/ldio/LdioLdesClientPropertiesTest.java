package org.openldes.ldio;

import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.pipeline.exception.InvalidConfigException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LdioLdesClientPropertiesTest {

	@Test
	void given_ExactlyOnceAndVersionMaterialisationAreBothExplicitlyEnabled_when_parseConfig_then_ThrowException() {
		final ComponentProperties properties = new ComponentProperties("pipeline", "cname", Map.of(
				LdioLdesClientPropertyKeys.USE_EXACTLY_ONCE_FILTER, String.valueOf(true),
				LdioLdesClientPropertyKeys.USE_VERSION_MATERIALISATION, String.valueOf(true)
		));

		assertThatThrownBy(() -> LdioLdesClientProperties.fromComponentProperties(properties))
				.isInstanceOf(InvalidConfigException.class)
				.hasMessage("Invalid config: \"The exactly once filter can not be enabled with version materialisation.\" .");
	}

	@Test
	void given_NoDynamicUrlsConfig_when_parseConfig_then_DefaultsAreReturned() {
		final ComponentProperties properties = new ComponentProperties("pipeline", "cname", Map.of());

		final LdioLdesClientProperties clientProperties = LdioLdesClientProperties.fromComponentProperties(properties);

		assertThat(clientProperties.isDynamicUrlsEnabled()).isFalse();
		assertThat(clientProperties.isAwaitNewUrlsEnabled()).isFalse();
		assertThat(clientProperties.getUrlCheckTimeout()).isEqualTo(Duration.ofSeconds(5));
	}

	@Test
	void given_DynamicUrlsConfig_when_parseConfig_then_ConfiguredValuesAreReturned() {
		final ComponentProperties properties = new ComponentProperties("pipeline", "cname", Map.of(
				LdioLdesClientPropertyKeys.DYNAMIC_URLS, "true",
				LdioLdesClientPropertyKeys.AWAIT_NEW_URLS, "true",
				LdioLdesClientPropertyKeys.URL_CHECK_TIMEOUT, "PT12S"
		));

		final LdioLdesClientProperties clientProperties = LdioLdesClientProperties.fromComponentProperties(properties);

		assertThat(clientProperties.isDynamicUrlsEnabled()).isTrue();
		assertThat(clientProperties.isAwaitNewUrlsEnabled()).isTrue();
		assertThat(clientProperties.getUrlCheckTimeout()).isEqualTo(Duration.ofSeconds(12));
	}

	@ParameterizedTest
	@ValueSource(strings = {"5 seconds", "PT0S", "-PT5S"})
	void given_InvalidUrlCheckTimeout_when_parseConfig_then_ThrowException(String timeout) {
		final ComponentProperties properties = new ComponentProperties("pipeline", "cname", Map.of(
				LdioLdesClientPropertyKeys.DYNAMIC_URLS, "true",
				LdioLdesClientPropertyKeys.URL_CHECK_TIMEOUT, timeout
		));

		assertThatThrownBy(() -> LdioLdesClientProperties.fromComponentProperties(properties))
				.isInstanceOf(InvalidConfigException.class)
				.hasMessageContaining(LdioLdesClientPropertyKeys.URL_CHECK_TIMEOUT);
	}
}