---
layout: default
parent: LDIO Outputs
title: Kafka Out
---

# LDIO Kafka Out

***Ldio:KafkaOut***

The LDIO Kafka Out sends messages to a [kafka topic](https://kafka.apache.org).
Two security protocols are supported:

- [NO SECURITY](#no-security)
- [SASL SSL PLAIN](#sasl-ssl-plain)

## Config

{% include ldio-generated/connectors/ldio-kafka-out.md %}

### Connection properties

{% include ldio-generated/groups/kafka-connection.md %}

{% include ldio-core/rdf-writer.md %}

## Example

### NO SECURITY

```yaml
outputs:
  - name: Ldio:KafkaOut
    config:
      bootstrap-servers: localhost:9092
      topic: quickstart-events
      key-property-path: <https://purl.org/geojson/vocab#properties>/<http://purl.org/dc/terms/title>
```

### SASL SSL PLAIN

```yaml
outputs:
  - name: Ldio:KafkaOut
    config:
      bootstrap-servers: localhost:9092
      topic: quickstart-events
      key-property-path: <https://purl.org/geojson/vocab#properties>/<http://purl.org/dc/terms/title>
      security-protocol: SASL_SSL_PLAIN
      sasl-jaas-user: client
      sasl-jaas-password: client-secret
```