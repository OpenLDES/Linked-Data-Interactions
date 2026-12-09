package org.openldes.ldio.auth;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import com.azure.identity.ClientSecretCredential;
import com.azure.identity.DefaultAzureCredential;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerToken;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerTokenCallback;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import javax.security.auth.callback.Callback;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.AppConfigurationEntry;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static javax.security.auth.login.AppConfigurationEntry.LoginModuleControlFlag.REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EntraIdOAuthBearerLoginCallbackHandlerTest {

	private static final String SCOPE = "https://my-ns.servicebus.windows.net/.default";

	@Test
	void shouldProvideEntraTokenToKafka() throws Exception {
		TokenCredential credential = mock(TokenCredential.class);
		OffsetDateTime expiresAt = OffsetDateTime.now().plusHours(1);
		when(credential.getTokenSync(any())).thenReturn(new AccessToken("jwt-token", expiresAt));
		var handler = new EntraIdOAuthBearerLoginCallbackHandler(options -> credential);
		handler.configure(Map.of(), "OAUTHBEARER", jaasEntries(Map.of("scope", SCOPE, "clientId", "my-client")));

		OAuthBearerTokenCallback callback = new OAuthBearerTokenCallback();
		handler.handle(new Callback[]{callback});

		OAuthBearerToken token = callback.token();
		assertThat(token.value()).isEqualTo("jwt-token");
		assertThat(token.lifetimeMs()).isEqualTo(expiresAt.toInstant().toEpochMilli());
		assertThat(token.scope()).containsExactly(SCOPE);
		assertThat(token.principalName()).isEqualTo("my-client");
		assertThat(token.toString()).doesNotContain("jwt-token");

		ArgumentCaptor<TokenRequestContext> context = ArgumentCaptor.forClass(TokenRequestContext.class);
		verify(credential).getTokenSync(context.capture());
		assertThat(context.getValue().getScopes()).containsExactly(SCOPE);
	}

	@Test
	void shouldWrapCredentialFailuresInIOException() {
		TokenCredential credential = mock(TokenCredential.class);
		when(credential.getTokenSync(any())).thenThrow(new RuntimeException("boom"));
		var handler = new EntraIdOAuthBearerLoginCallbackHandler(options -> credential);
		handler.configure(Map.of(), "OAUTHBEARER", jaasEntries(Map.of("scope", SCOPE)));

		assertThatThrownBy(() -> handler.handle(new Callback[]{new OAuthBearerTokenCallback()}))
				.isInstanceOf(IOException.class)
				.hasRootCauseMessage("boom");
	}

	@Test
	void shouldRejectUnsupportedCallbacks() {
		var handler = new EntraIdOAuthBearerLoginCallbackHandler(options -> mock(TokenCredential.class));
		handler.configure(Map.of(), "OAUTHBEARER", jaasEntries(Map.of("scope", SCOPE)));

		assertThatThrownBy(() -> handler.handle(new Callback[]{new NameCallback("name")}))
				.isInstanceOf(UnsupportedCallbackException.class);
	}

	@Test
	void shouldRejectInvalidConfiguration() {
		var handler = new EntraIdOAuthBearerLoginCallbackHandler(options -> mock(TokenCredential.class));
		List<AppConfigurationEntry> validEntries = jaasEntries(Map.of("scope", SCOPE));

		assertThatThrownBy(() -> handler.configure(Map.of(), "PLAIN", validEntries))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> handler.configure(Map.of(), "OAUTHBEARER", jaasEntries(Map.of())))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("scope");
		assertThatThrownBy(() -> handler.handle(new Callback[]{new OAuthBearerTokenCallback()}))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void shouldCreateClientSecretCredentialWhenSecretProvided() {
		TokenCredential credential = EntraIdOAuthBearerLoginCallbackHandler.createCredential(
				Map.of("tenantId", "tenant", "clientId", "client", "clientSecret", "secret"));

		assertThat(credential).isInstanceOf(ClientSecretCredential.class);
	}

	@Test
	void shouldRequireTenantAndClientIdWithSecret() {
		Map<String, String> options = Map.of("clientSecret", "secret");

		assertThatThrownBy(() -> EntraIdOAuthBearerLoginCallbackHandler.createCredential(options))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void shouldFallBackToDefaultAzureCredential() {
		assertThat(EntraIdOAuthBearerLoginCallbackHandler.createCredential(Map.of("clientId", "managed-identity")))
				.isInstanceOf(DefaultAzureCredential.class);
	}

	private static List<AppConfigurationEntry> jaasEntries(Map<String, ?> options) {
		return List.of(new AppConfigurationEntry(OAuthBearerLoginModule.class.getName(), REQUIRED, options));
	}

}
