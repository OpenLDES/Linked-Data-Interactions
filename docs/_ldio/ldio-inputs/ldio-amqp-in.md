---
layout: default
parent: LDIO Inputs
title: AMQP In
---

# LDIO AMQP In

***Ldio:AmqpIn***

The LDIO AMQP In listens to messages from
an [AMQP 1.0 queue](https://www.amqp.org/resources/specifications).

## Config

{% include ldio-generated/connectors/ldio-amqp-in.md %}

{% include ldio-generated/groups/amqp-connection.md %}

When the header of the message contains a "contentType" property, the listener will use the content type provided by
the header instead of the configured content-type.

## Example

```yaml
      input:
        name: Ldio:AmqpIn
        config:
          remote-url: amqp://localhost:61616
          username: artemis
          password: artemis
          queue: example
          content-type: application/ld+json
```

## Pausing

When paused, this component will not receive any messages from the queue and will start syncing with the queue when
unpaused.