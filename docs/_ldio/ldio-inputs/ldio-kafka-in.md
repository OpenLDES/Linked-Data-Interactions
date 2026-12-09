---
layout: default
parent: LDIO Inputs
title: Kafka In
---

# LDIO Kafka In
{: .no_toc }

***Ldio:KafkaIn***

The LDIO Kafka In listens to messages from a [kafka topic](https://kafka.apache.org).

<details open markdown="block">
  <summary>
    Table of contents
  </summary>
  {: .text-delta }
1. TOC
{:toc}
</details>

## Security protocols

Three security protocols are supported to connect to the kafka broker.

### NO SECURITY

The default: no authentication and no encryption.

### SASL SSL PLAIN

Authenticates with a username and password (SASL `PLAIN`) over SSL.

To connect to Azure Event Hubs with a shared access key, use `$ConnectionString` as user and the connection string
of a shared access policy with _Listen_ rights as password.

{% include ldio-core/kafka-entra.md role="Azure Event Hubs Data Receiver" %}

Kafka In authenticates when the pipeline starts: when no token can be obtained, the pipeline fails to start.

## Config

| Property                | Description                                                                                              | Required | Default                                   | Example                                       | Supported values                                                                                                        |
|-------------------------|----------------------------------------------------------------------------------------------------------|----------|-------------------------------------------|-----------------------------------------------|-------------------------------------------------------------------------------------------------------------------------|
| _content-type_          | Any content type supported by Apache Jena                                                                | No       | application/n-quads                       | application/n-quads                           | Any type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax) |
| _bootstrap-servers_     | Comma separated list of uris of the bootstrap servers                                                    | Yes      | N/A                                       | localhost:9012                                | url                                                                                                                     |
| _topics_                | Names of the topics (comma separated)                                                                    | Yes      | N/A                                       | quickstart-events                             | String                                                                                                                  |
| _group-id_              | Group identifier the consumer belongs to                                                                 | No       | ldio-[orchestrator.name]-[pipeline.name]  | group-1                                       | String                                                                                                                  |
| _auto-offset-reset_     | Where to start reading when there is no committed offset                                                 | No       | earliest                                  | latest                                        | earliest, latest or none                                                                                                |
| _security-protocol_     | Security protocol to be used to connect to the kafka broker                                              | No       | NO_AUTH                                   | SASL_SSL_PLAIN                                | NO_AUTH, SASL_SSL_PLAIN or SASL_SSL_ENTRA                                                                               |
| _sasl-jaas-user_        | Username (SASL_SSL_PLAIN)                                                                                | No       | null                                      | client                                        | String                                                                                                                  |
| _sasl-jaas-password_    | Password (SASL_SSL_PLAIN)                                                                                | No       | null                                      | secret                                        | String                                                                                                                  |
| _entra-tenant-id_       | Entra tenant id, required together with _entra-client-secret_ (SASL_SSL_ENTRA)                           | No       | null                                      | 00000000-0000-0000-0000-000000000000          | String                                                                                                                  |
| _entra-client-id_       | Client id of the app registration, or of the user-assigned managed identity without secret (SASL_SSL_ENTRA) | No    | null                                      | 11111111-1111-1111-1111-111111111111          | String                                                                                                                  |
| _entra-client-secret_   | Client secret of the app registration (SASL_SSL_ENTRA)                                                   | No       | null                                      | my-client-secret                              | String                                                                                                                  |
| _entra-scope_           | Token scope (SASL_SSL_ENTRA)                                                                             | No       | `https://<first bootstrap host>/.default` | https://my-ns.servicebus.windows.net/.default | url                                                                                                                     |
| _entra-authority-host_  | Entra authority host, for sovereign clouds (SASL_SSL_ENTRA)                                              | No       | `https://login.microsoftonline.com/`      | https://login.chinacloudapi.cn/               | url                                                                                                                     |

## Example

### NO SECURITY

```yaml
input:
  name: Ldio:KafkaIn
  config:
    content-type: application/n-quads
    topics: quickstart-events
    bootstrap-servers: localhost:9092
```

### SASL SSL PLAIN

```yaml
input:
  name: Ldio:KafkaIn
  config:
    content-type: application/n-quads
    topics: quickstart-events
    bootstrap-servers: localhost:9092
    group-id: testing_group
    security-protocol: SASL_SSL_PLAIN
    sasl-jaas-user: client
    sasl-jaas-password: client-secret
```

### SASL SSL ENTRA with environment variables, managed identity or workload identity

```yaml
input:
  name: Ldio:KafkaIn
  config:
    content-type: application/n-quads
    topics: my-event-hub
    bootstrap-servers: my-namespace.servicebus.windows.net:9093
    group-id: ldio-consumer
    security-protocol: SASL_SSL_ENTRA
```

Passing the `AZURE_*` environment variables to the LDIO container:

```shell
docker run -e AZURE_TENANT_ID -e AZURE_CLIENT_ID -e AZURE_CLIENT_SECRET \
  -v ./application.yml:/ldio/application.yml <ldio-image>
```

### SASL SSL ENTRA with a service principal

The secret is taken from an environment variable (pipelines in the `application.yml` only):

```yaml
input:
  name: Ldio:KafkaIn
  config:
    content-type: application/n-quads
    topics: my-event-hub
    bootstrap-servers: my-namespace.servicebus.windows.net:9093
    group-id: ldio-consumer
    security-protocol: SASL_SSL_ENTRA
    entra-tenant-id: 00000000-0000-0000-0000-000000000000
    entra-client-id: 11111111-1111-1111-1111-111111111111
    entra-client-secret: ${ENTRA_CLIENT_SECRET}
```

## Pausing

When paused, this component will stop listening to the kafka topics.
When resumed, it will try to resync with all topics.
