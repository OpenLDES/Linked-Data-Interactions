package org.openldes.ldio.auth;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import com.azure.identity.AzureAuthorityHosts;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.azure.identity.DefaultAzureCredentialBuilder;
import org.apache.commons.lang3.StringUtils;
import org.apache.kafka.common.security.auth.AuthenticateCallbackHandler;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerToken;
import org.apache.kafka.common.security.oauthbearer.OAuthBearerTokenCallback;

import javax.security.auth.callback.Callback;
import javax.security.auth.callback.UnsupportedCallbackException;
import javax.security.auth.login.AppConfigurationEntry;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Kafka SASL/OAUTHBEARER login callback handler that obtains access tokens from Microsoft Entra ID.
 * <p>
 * Used to authenticate against the Kafka endpoint of Azure Event Hubs. The credential settings are read from the
 * options of the {@link OAuthBearerLoginModule} JAAS entry:
 * <ul>
 *     <li>{@value #SCOPE_OPTION} (required): token scope, e.g. {@code https://my-ns.servicebus.windows.net/.default}</li>
 *     <li>{@value #TENANT_ID_OPTION} (optional): Entra tenant id</li>
 *     <li>{@value #CLIENT_ID_OPTION} (optional): client id of the app registration or user-assigned managed identity</li>
 *     <li>{@value #CLIENT_SECRET_OPTION} (optional): client secret; when present a client secret credential is used,
 *     otherwise the {@code DefaultAzureCredential} chain (environment, workload identity, managed identity, Azure CLI, ...)</li>
 *     <li>{@value #AUTHORITY_HOST_OPTION} (optional): Entra authority host, e.g. {@code https://login.chinacloudapi.cn/}
 *     for Azure China; defaults to the Azure public cloud</li>
 * </ul>
 * Kafka invokes this handler again before the token expires, so token refresh is handled by the Kafka client.
 */
public class EntraIdOAuthBearerLoginCallbackHandler implements AuthenticateCallbackHandler {

	public static final String SCOPE_OPTION = "scope";
	public static final String TENANT_ID_OPTION = "tenantId";
	public static final String CLIENT_ID_OPTION = "clientId";
	public static final String CLIENT_SECRET_OPTION = "clientSecret";
	public static final String AUTHORITY_HOST_OPTION = "authorityHost";

	/**
	 * Authority hosts of the Microsoft clouds, which support Entra instance discovery. Instance discovery is
	 * disabled for any other authority host (e.g. Azure Stack or a private identity provider).
	 */
	private static final Set<String> MICROSOFT_AUTHORITY_HOSTS = Set.of(
			AzureAuthorityHosts.AZURE_PUBLIC_CLOUD, AzureAuthorityHosts.AZURE_CHINA,
			AzureAuthorityHosts.AZURE_GOVERNMENT, AzureAuthorityHosts.AZURE_GERMANY);

	private static final String DEFAULT_PRINCIPAL = "ldio";

	private final Function<Map<String, ?>, TokenCredential> credentialFactory;
	private TokenCredential credential;
	private TokenRequestContext tokenRequestContext;
	private String principalName;

	/**
	 * Used by Kafka, which instantiates the configured login callback handler class reflectively.
	 */
	public EntraIdOAuthBearerLoginCallbackHandler() {
		this(EntraIdOAuthBearerLoginCallbackHandler::createCredential);
	}

	EntraIdOAuthBearerLoginCallbackHandler(Function<Map<String, ?>, TokenCredential> credentialFactory) {
		this.credentialFactory = credentialFactory;
	}

	@Override
	public void configure(Map<String, ?> configs, String saslMechanism, List<AppConfigurationEntry> jaasConfigEntries) {
		if (!OAuthBearerLoginModule.OAUTHBEARER_MECHANISM.equals(saslMechanism)) {
			throw new IllegalArgumentException("Unexpected SASL mechanism: " + saslMechanism);
		}
		if (jaasConfigEntries == null || jaasConfigEntries.size() != 1) {
			throw new IllegalArgumentException("Expected exactly one JAAS configuration entry for %s"
					.formatted(OAuthBearerLoginModule.class.getName()));
		}
		final Map<String, ?> options = jaasConfigEntries.getFirst().getOptions();
		final String scope = getOption(options, SCOPE_OPTION);
		if (StringUtils.isBlank(scope)) {
			throw new IllegalArgumentException("Missing required JAAS option '%s'".formatted(SCOPE_OPTION));
		}
		this.tokenRequestContext = new TokenRequestContext().addScopes(scope);
		this.principalName = StringUtils.defaultIfBlank(getOption(options, CLIENT_ID_OPTION), DEFAULT_PRINCIPAL);
		this.credential = credentialFactory.apply(options);
	}

	@Override
	public void handle(Callback[] callbacks) throws IOException, UnsupportedCallbackException {
		if (credential == null) {
			throw new IllegalStateException("Callback handler is not configured");
		}
		for (Callback callback : callbacks) {
			if (callback instanceof OAuthBearerTokenCallback tokenCallback) {
				tokenCallback.token(fetchToken());
			} else {
				throw new UnsupportedCallbackException(callback);
			}
		}
	}

	@Override
	public void close() {
		// nothing to release
	}

	private OAuthBearerToken fetchToken() throws IOException {
		final AccessToken accessToken;
		try {
			accessToken = credential.getTokenSync(tokenRequestContext);
		} catch (RuntimeException e) {
			throw new IOException("Failed to obtain an access token from Microsoft Entra ID", e);
		}
		if (accessToken == null) {
			throw new IOException("Microsoft Entra ID returned no access token");
		}
		return new EntraIdOAuthBearerToken(accessToken, Set.copyOf(tokenRequestContext.getScopes()), principalName);
	}

	static TokenCredential createCredential(Map<String, ?> options) {
		final String tenantId = getOption(options, TENANT_ID_OPTION);
		final String clientId = getOption(options, CLIENT_ID_OPTION);
		final String clientSecret = getOption(options, CLIENT_SECRET_OPTION);
		final String authorityHost = getOption(options, AUTHORITY_HOST_OPTION);

		if (StringUtils.isNotBlank(clientSecret)) {
			if (StringUtils.isAnyBlank(tenantId, clientId)) {
				throw new IllegalArgumentException("Options '%s' and '%s' are required when '%s' is provided"
						.formatted(TENANT_ID_OPTION, CLIENT_ID_OPTION, CLIENT_SECRET_OPTION));
			}
			final ClientSecretCredentialBuilder builder = new ClientSecretCredentialBuilder()
					.tenantId(tenantId)
					.clientId(clientId)
					.clientSecret(clientSecret);
			if (StringUtils.isNotBlank(authorityHost)) {
				builder.authorityHost(authorityHost);
				if (!isMicrosoftAuthorityHost(authorityHost)) {
					builder.disableInstanceDiscovery();
				}
			}
			return builder.build();
		}

		final DefaultAzureCredentialBuilder builder = new DefaultAzureCredentialBuilder();
		if (StringUtils.isNotBlank(authorityHost)) {
			builder.authorityHost(authorityHost);
			if (!isMicrosoftAuthorityHost(authorityHost)) {
				builder.disableInstanceDiscovery();
			}
		}
		if (StringUtils.isNotBlank(tenantId)) {
			builder.tenantId(tenantId);
		}
		if (StringUtils.isNotBlank(clientId)) {
			builder.managedIdentityClientId(clientId);
			builder.workloadIdentityClientId(clientId);
		}
		return builder.build();
	}

	private static boolean isMicrosoftAuthorityHost(String authorityHost) {
		final String normalized = StringUtils.appendIfMissing(authorityHost.trim().toLowerCase(), "/");
		return MICROSOFT_AUTHORITY_HOSTS.contains(normalized);
	}

	private static String getOption(Map<String, ?> options, String key) {
		final Object value = options.get(key);
		return value == null ? null : value.toString();
	}

	record EntraIdOAuthBearerToken(AccessToken accessToken, Set<String> scope,
	                               String principalName) implements OAuthBearerToken {
		@Override
		public String value() {
			return accessToken.getToken();
		}

		@Override
		public long lifetimeMs() {
			return accessToken.getExpiresAt().toInstant().toEpochMilli();
		}

		@Override
		public Long startTimeMs() {
			return null;
		}

		@Override
		public String toString() {
			return "EntraIdOAuthBearerToken[principalName=%s, scope=%s, lifetimeMs=%d]"
					.formatted(principalName, scope, lifetimeMs());
		}
	}
}
