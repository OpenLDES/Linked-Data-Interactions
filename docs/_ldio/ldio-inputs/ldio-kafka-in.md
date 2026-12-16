---
layout: default
parent: LDIO Inputs
title: Kafka In
---

# LDIO Kafka In

***Ldio:KafkaIn***

The LDIO Kafka In listens to messages from a [kafka topic](https://kafka.apache.org).

Two security protocols are supported:

- [NO SECURITY](#no-security)
- [SASL SSL PLAIN](#sasl-ssl-plain)

## Config

{% include ldio-generated/connectors/ldio-kafka-in.md %}

### Connection properties

{% include ldio-generated/groups/kafka-connection.md %}

## Example

### NO SECURITY

```yaml
outputs:
  - name: Ldio:KafkaIn
    config:
      content-type: application/n-quads
      topics: quickstart-events
      bootstrap-servers: localhost:9092
```

### SASL SSL PLAIN

```yaml
outputs:
  - name: Ldio:KafkaIn
    config:
      content-type: application/n-quads
      topics: quickstart-events
      bootstrap-servers: localhost:9092
      group-id: testing_group
      security-protocol: SASL_SSL_PLAIN
      sasl-jaas-user: client
      sasl-jaas-password: client-secret
```

## Pausing

When paused, this component will stop listening to the kafka topics.
When resumed, it will try to resync with all topics.