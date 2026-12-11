---
layout: default
parent: LDIO Outputs
title: Internal Out
---

# LDIO Internal Out

***Ldio:InternalOut***

The LDIO Internal Out hands every model to another pipeline in the same LDIO. That pipeline starts with
[Ldio:InternalIn](../ldio-inputs/ldio-internal-in) and has its own transformers and outputs.

To send the same data to several pipelines, add one `Ldio:InternalOut` per target pipeline.

## Config

| Property           | Description                                                    | Required | Default | Example    | Supported values |
|:-------------------|:---------------------------------------------------------------|:---------|:--------|:-----------|:-----------------|
| _pipeline_         | Name of the target pipeline.                                   | Yes      | N/A     | `enrich`   | Pipeline name    |
| _fallback-pipeline_ | Pipeline that receives the models when _pipeline_ doesn't exist. | No | N/A     | `unrouted` | Pipeline name    |

Neither may be the pipeline of the output itself.

## Routing rules

1. _pipeline_, if a pipeline with that name exists and starts with `Ldio:InternalIn`.
2. Otherwise _fallback-pipeline_, if that exists.
3. Otherwise the model is dropped, a warning is logged and `ldio_internal_unrouted` is incremented.

Target pipelines are looked up for every model, so they may be created after the source pipeline.

The target pipeline receives a **copy** of the model, so its transformers can't affect the other outputs of the
source pipeline.

### Synchronous delivery

The target pipeline runs in the thread of the source pipeline. `accept` only returns once the target pipeline has
handled the model, so for example a Kafka offset is only committed after that. Errors in the target pipeline
travel back to the source pipeline, exactly like an error in any other output.

When a target pipeline is **halted**, delivery blocks until it is resumed, so the source pipeline stops as well.
With `Ldio:KafkaIn`, a halt longer than the consumer's `max.poll.interval.ms` causes a rebalance; the uncommitted
records are then delivered again after the resume. When a halted target is **deleted**, the blocked delivery fails.

### Loops

A pipeline must not deliver to itself, directly or through other pipelines. Delivering to the own pipeline is
rejected when the pipeline is created. Loops through other pipelines are detected when a model is delivered: the
delivery fails if the target pipeline can, through its own `Ldio:InternalOut` outputs (_pipeline_ or
_fallback-pipeline_), reach the source pipeline again.

## Metrics

| Metric                   | Description                                                 | Tags            |
|:-------------------------|:------------------------------------------------------------|:----------------|
| `ldio_internal_routed`   | Models delivered to a target pipeline                       | `pipeline.name` |
| `ldio_internal_unrouted` | Models dropped because no target or fallback pipeline exists | `pipeline.name` |

Both are tagged with the source pipeline.

## Example

The full member goes to an LDES, and a copy goes to pipeline `members-public`, which removes a sensitive property
before publishing.

```yaml
name: members-source
input:
  name: Ldio:KafkaIn
  config:
    bootstrap-servers: "kafka:9092"
    topics: "members"
    group-id: "ldio-members-source"
    content-type: application/n-quads
  adapter:
    name: Ldio:RdfAdapter
outputs:
  - name: Ldio:HttpOut
    config:
      endpoint: "http://ldes-server:8080/members"
  - name: Ldio:InternalOut
    config:
      pipeline: members-public
---
name: members-public
input:
  name: Ldio:InternalIn
transformers:
  - name: Ldio:SparqlConstructTransformer
    config:
      query: "/ldio/queries/members-public.rq"
outputs:
  - name: Ldio:HttpOut
    config:
      endpoint: "http://ldes-server:8080/members-public"
```
