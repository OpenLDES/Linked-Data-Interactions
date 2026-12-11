# Kafka processors

## Kafka IN

This output component listens to messages from a [kafka topic](https://kafka.apache.org).

Three security protocols are supported:
- [NO SECURITY](#no-security)
- [SASL SSL PLAIN](#sasl-ssl-plain)
- [SASL SSL ENTRA](#sasl-ssl-entra-azure-event-hubs) (Azure Event Hubs with Microsoft Entra ID)

### NO SECURITY

The following configuration is supported:

```yaml
outputs:
  - name: org.openldes.ldio.LdioKafkaOut
    config:
      content-type: { any content type supported by Apache Jena }
      topics: { comma separated list of topics }
      bootstrap-servers: { comma separated list of uris of the bootstrap servers }
      group-id: { optional group identifier - if missing a random group id is generated (ldio-[orchestrator.name]-[pipeline.name]) }
```

Example:
```yaml
outputs:
  - name: org.openldes.ldio.LdioKafkaOut
    config:
      content-type: application/n-quads
      topics: quickstart-events
      bootstrap-servers: localhost:9092
      group-id: testing_group
```

### SASL SSL PLAIN

The following configuration is supported:

```yaml
outputs:
  - name: org.openldes.ldio.LdioKafkaOut
    config:
      content-type: { any content type supported by Apache Jena }
      topics: { comma separated list of topics }
      bootstrap-servers: { uri of the bootstrap server }
      group-id: { optional group identifier }
      security-protocol: SASL_SSL_PLAIN
      sasl-jaas-user: { username }
      sasl-jaas-password: { password }
```

Example:
```yaml
outputs:
  - name: org.openldes.ldio.LdioKafkaOut
    config:
      content-type: application/n-quads
      topics: quickstart-events
      bootstrap-servers: localhost:9092
      group-id: testing_group
      security-protocol: SASL_SSL_PLAIN
      sasl-jaas-user: client
      sasl-jaas-password: client-secret
```

### SASL SSL ENTRA (Azure Event Hubs)

Authenticates against the [Kafka endpoint of Azure Event Hubs](https://learn.microsoft.com/azure/event-hubs/azure-event-hubs-kafka-overview)
with a Microsoft Entra ID token (SASL `OAUTHBEARER` over SSL). Tokens are refreshed automatically before they expire.

The identity needs the `Azure Event Hubs Data Receiver` role (Kafka IN) or the `Azure Event Hubs Data Sender` role
(Kafka OUT) on the Event Hubs namespace or event hub.

| Property            | Description                                                                                       | Required | Default                                   |
|---------------------|---------------------------------------------------------------------------------------------------|----------|-------------------------------------------|
| security-protocol   | `SASL_SSL_ENTRA`                                                                                  | Yes      | NO_AUTH                                   |
| entra-tenant-id     | Entra tenant id. Required together with `entra-client-secret`                                     | No       | null                                      |
| entra-client-id     | Client id of the app registration, or of the user-assigned managed identity when no secret is set | No       | null                                      |
| entra-client-secret | Client secret of the app registration                                                             | No       | null                                      |
| entra-scope         | Token scope                                                                                       | No       | `https://<first bootstrap host>/.default` |
| entra-authority-host | Entra authority host, e.g. `https://login.chinacloudapi.cn/` (Azure China) or `https://login.microsoftonline.us/` (Azure Government). Entra instance discovery is disabled for hosts other than the Microsoft clouds | No | `https://login.microsoftonline.com/` |

Credential selection:
- `entra-client-secret` set: a service principal (client secret credential) is used with `entra-tenant-id` and `entra-client-id`.
- otherwise: the [DefaultAzureCredential](https://learn.microsoft.com/java/api/overview/azure/identity-readme#defaultazurecredential)
  chain is used (environment variables, workload identity, managed identity, Azure CLI, ...).
  `entra-client-id` selects a user-assigned managed identity, `entra-tenant-id` restricts the tenant.

Example with managed identity:
```yaml
inputs:
  - name: Ldio:KafkaIn
    config:
      content-type: application/n-quads
      topics: my-event-hub
      bootstrap-servers: my-namespace.servicebus.windows.net:9093
      group-id: ldio-consumer
      security-protocol: SASL_SSL_ENTRA
```

Example with a service principal:
```yaml
inputs:
  - name: Ldio:KafkaIn
    config:
      content-type: application/n-quads
      topics: my-event-hub
      bootstrap-servers: my-namespace.servicebus.windows.net:9093
      group-id: ldio-consumer
      security-protocol: SASL_SSL_ENTRA
      entra-tenant-id: 00000000-0000-0000-0000-000000000000
      entra-client-id: 11111111-1111-1111-1111-111111111111
      entra-client-secret: my-client-secret
```

## Kafka OUT

This output component sends messages to a [kafka topic](https://kafka.apache.org).
Three security protocols are supported:
- NO SECURITY
- SASL SSL PLAIN
- SASL SSL ENTRA (Azure Event Hubs with Microsoft Entra ID, see [SASL SSL ENTRA](#sasl-ssl-entra-azure-event-hubs))


### Configuration

| Property             | Description                                                         | Required | Default | Example                          | Supported values                                                                     |
|----------------------|---------------------------------------------------------------------|----------|---------|----------------------------------|--------------------------------------------------------------------------------------|
| content-type         | Any content type supported by Apache Jena                           | Yes      | N/A     | application/n-quads              | String                                                                               |
| bootstrap-servers    | Comma separated list of uris of the bootstrap servers               | Yes      | N/A     | localhost:9012                   | url                                                                                  |
| topic                | Name of the topic                                                   | Yes      | N/A     | quickstart-events                | String                                                                               |
| key-property-path    | Optional property path to extract the kafka key from the data model | No       | null    | <http://purl.org/dc/terms/title> | [ARQ property path](https://jena.apache.org/documentation/query/property_paths.html) |
| security-protocol    | Security protocol to be used to connect to the kafka broker         | No       | NO_AUTH | SASL_SSL_PLAIN                   | NO_AUTH, SASL_SSL_PLAIN or SASL_SSL_ENTRA                                            |
| sasl-jaas-user       | Username used in the security protocol                              | No       | null    | client                           | String                                                                               |
| sasl-jaas-password   | Password used in the security protocol                              | No       | null    | secret                           | String                                                                               |
| entra-tenant-id      | Entra tenant id (SASL_SSL_ENTRA)                                    | No       | null    | 00000000-0000-...                | String                                                                               |
| entra-client-id      | Entra client id or user-assigned managed identity (SASL_SSL_ENTRA)  | No       | null    | 11111111-1111-...                | String                                                                               |
| entra-client-secret  | Entra client secret (SASL_SSL_ENTRA)                                | No       | null    | secret                           | String                                                                               |
| entra-scope          | Token scope (SASL_SSL_ENTRA)                                        | No       | `https://<first bootstrap host>/.default` | https://my-ns.servicebus.windows.net/.default | url                                         |
| entra-authority-host | Entra authority host (SASL_SSL_ENTRA)                               | No       | `https://login.microsoftonline.com/` | https://login.chinacloudapi.cn/ | url                                                                    |

Example

```yaml
outputs:
  - name: org.openldes.ldio.LdioKafkaOut
    config:
      content-type: application/n-quads
      bootstrap-servers: localhost:9092
      topic: quickstart-events
      key-property-path: <https://purl.org/geojson/vocab#properties>/<http://purl.org/dc/terms/title>
      security-protocol: SASL_SSL_PLAIN
      sasl-jaas-user: client
      sasl-jaas-password: client-secret
```