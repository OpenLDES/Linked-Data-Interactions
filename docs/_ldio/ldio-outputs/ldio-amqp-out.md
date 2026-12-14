---
layout: default
parent: LDIO Outputs
title: AMQP Out
---

# LDIO AMQP Out

***Ldio:AmqpOut***

The LDIO AMQP Out sends messages to an [AMQP 1.0 queue](https://www.amqp.org/resources/specifications).
The content-type configured in the rdf-writer.content-type
is added as a header to the message with key "contentType".

## Config

{% include ldio-generated/groups/amqp-connection.md %}

{% include ldio-core/rdf-writer.md %}

## Example

```yaml
      outputs:
        - name: Ldio:AmqpOut
          config:
            remote-url: amqp://localhost:61616
            username: artemis
            password: artemis
            queue: example
            rdf-writer:
              content-type: application/n-quads
```