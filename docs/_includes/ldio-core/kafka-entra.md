### SASL SSL ENTRA (Azure Event Hubs)

Authenticates against the [Kafka endpoint of Azure Event Hubs](https://learn.microsoft.com/azure/event-hubs/azure-event-hubs-kafka-overview)
with a [Microsoft Entra ID](https://learn.microsoft.com/entra/fundamentals/whatis) access token (SASL `OAUTHBEARER` over SSL)
instead of a shared access key.
The Kafka client fetches a new token before the current one expires, so the pipeline keeps running without a restart.

Requirements on the Azure side:

- An Event Hubs namespace in the **Standard** tier or higher (the Basic tier has no Kafka endpoint).
- The identity LDIO authenticates with needs the **{{ include.role }}** role on the namespace or the event hub.
  Management roles such as _Owner_, _Contributor_ or _Reader_ do not grant access to the data.
  Role assignments can take a few minutes to take effect.
- Outbound access to port `9093`, and the client IP must be allowed by the namespace firewall (_Networking_).
- The topic is the name of the event hub. Event hubs are not created automatically.

The credential is selected as follows:

1. **_entra-client-secret_ is configured**: LDIO authenticates as that app registration (service principal), using
   _entra-tenant-id_ and _entra-client-id_. These properties take precedence over any `AZURE_*` environment variable.
2. **Otherwise**: LDIO uses the [DefaultAzureCredential](https://learn.microsoft.com/java/api/overview/azure/identity-readme#defaultazurecredential)
   of the Azure Identity library, which tries the following sources in order and uses the first one available:
    - environment variables `AZURE_TENANT_ID`, `AZURE_CLIENT_ID` and `AZURE_CLIENT_SECRET` (all three are required)
    - [workload identity](https://learn.microsoft.com/azure/aks/workload-identity-overview) on AKS
    - [managed identity](https://learn.microsoft.com/entra/identity/managed-identities-azure-resources/overview) on
      Azure VMs, App Service, Container Apps, ...
    - developer tools such as the Azure CLI (`az login`) or the Azure tools of IntelliJ

   With this option the pipeline configuration contains no credentials at all, and the same configuration works on a
   developer machine and in Azure.

The `AZURE_*` variables are read by the Azure Identity library, not by LDIO. Other names (e.g. `ENTRA_CLIENT_SECRET`) are
only used when the pipeline configuration references them, e.g. `entra-client-secret: ${ENTRA_CLIENT_SECRET}`.
Such placeholders are resolved by Spring for pipelines defined in the `application.yml`, but not for pipelines added
through the pipeline management API: use the `AZURE_*` variables for those.

{: .note }
The LDIO Docker image does not contain the Azure CLI, so `az login` on the host is **not** picked up inside a container.
Pass the `AZURE_*` environment variables instead, or use a managed or workload identity when running in Azure.

{: .note }
Do not put a client secret in a configuration file that is packaged in an image or committed to version control.
Use environment variables or a secret store instead. Client secrets expire: renew them in the app registration
(_Certificates & secrets_) before the expiry date. Managed and workload identities have no secret to manage.

Common errors:

| Error                                                                         | Likely cause                                                                                          |
|:------------------------------------------------------------------------------|:------------------------------------------------------------------------------------------------------|
| `Failed to obtain an access token from Microsoft Entra ID`                    | No credential available, or invalid tenant id, client id or secret. The cause is logged with it.      |
| `EnvironmentCredential authentication unavailable`                            | Not all three `AZURE_*` variables reach the process (e.g. not passed to the container with `-e`).     |
| `TopicAuthorizationException: The request was rejected by firewall checks`    | The client IP is not allowed by the namespace firewall.                                               |
| `TopicAuthorizationException: Not authorized to access topics`                | Authenticated, but the identity lacks the {{ include.role }} role, or the event hub does not exist.  |
| Connection timeouts                                                           | Outbound port `9093` is blocked.                                                                      |
