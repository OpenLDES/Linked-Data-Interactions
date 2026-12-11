---
layout: default
parent: LDIO Inputs
title: Internal In
---

# LDIO Internal In

***Ldio:InternalIn***

The LDIO Internal In starts a pipeline that receives models from [Ldio:InternalOut](../ldio-outputs/ldio-internal-out)
in other pipelines of the same LDIO. The sending pipeline addresses it by **pipeline name**.

It receives RDF models directly, so it needs no adapter.

## Config

This component has no config.

## Example

```yaml
name: customer-acme
input:
  name: Ldio:InternalIn
transformers: [ ]
outputs:
  - name: Ldio:HttpOut
    config:
      endpoint: http://ldes-server/customer-acme
```

## Pausing

When paused, models sent to this pipeline wait until it is resumed. Because delivery is synchronous, the sending
pipeline waits as well. When the pipeline is deleted while paused, waiting deliveries fail and the error is returned
to the sending pipeline.
