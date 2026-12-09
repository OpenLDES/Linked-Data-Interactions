package org.openldes.ldio.auth;

/**
 * Microsoft Entra ID settings used to authenticate against Kafka (Azure Event Hubs). All values are optional.
 *
 * @param tenantId      Entra tenant id, required together with a client secret
 * @param clientId      client id of the app registration, or of the user-assigned managed identity without secret
 * @param clientSecret  client secret of the app registration
 * @param scope         token scope, defaults to {@code https://<first bootstrap host>/.default}
 * @param authorityHost Entra authority host, defaults to the Azure public cloud ({@code https://login.microsoftonline.com/})
 */
public record EntraIdSettings(String tenantId, String clientId, String clientSecret, String scope,
                              String authorityHost) {
}
