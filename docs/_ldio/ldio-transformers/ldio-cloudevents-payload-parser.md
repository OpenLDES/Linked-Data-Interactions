---
layout: default
parent: LDIO Transformers
title: CloudEvents Payload Parser
---

# LDIO CloudEvents Payload Parser

***Ldio:CloudEventsPayloadParser***

The LDIO CloudEvents Payload Parser is a transformer that converts the `data` payload of a CloudEvent into RDF. It is
meant to follow the [`Ldio:CloudEventsHttpIn`](../ldio-inputs/ldio-cloudevents-http-in), which delivers each event as a
model in which `data` is an `rdf:JSON` literal. The parser selects a JSON-LD context based on the `dataschema` of the
event, applies it to the payload and adds the resulting triples to the event model.

Events that have no `data`, no `dataschema`, or a `dataschema` without a configured context are passed on unchanged.
Payloads can use the keywords `@type`, `@value`, `@language` and `@direction`. Payloads that contain any other
JSON-LD keyword (such as `@context` or `@id`) are not parsed and are passed on unchanged, so that a payload can never
redefine its own context, load a document or name a node.

## Config

| Property                       | Description                                                                                                                                                         | Required | Default | Example                           | Supported values                                                                         |
|:-------------------------------|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------|:---------|:--------|:----------------------------------|:-----------------------------------------------------------------------------------------|
| _payload-contexts.[i].dataschema_ | The `dataschema` of the events that the context at the same index applies to. Entries are numbered from 0 and read until an index has no `dataschema`.            | Yes (at least entry 0) | N/A | https://example.org/schemas/a.json | String (IRI)                                                                             |
| _payload-contexts.[i].context_ | The JSON-LD context for the matching `dataschema`: an `http(s)` URL, a `file:` URI, a path on the file system, or an inline JSON object (a value starting with `{`) | Yes (per entry) | N/A | /ldio/contexts/a.jsonld | http(s) URL, `file:` URI, file system path or inline JSON |
| _max-jsonld-cache-capacity_    | The maximum number of JSON-LD contexts kept in the cache                                                                                                            | No       | 100     | 100                               | Integer                                                                                  |

## Example

```yaml
orchestrator:
  pipelines:
    - name: cloudevents-pipeline
      input:
        name: Ldio:CloudEventsHttpIn
        config:
          url: https://example.org/feed
      transformers:
        - name: Ldio:CloudEventsPayloadParser
          config:
            payload-contexts.0.dataschema: https://example.org/schemas/a.json
            payload-contexts.0.context: /ldio/contexts/a.jsonld
            payload-contexts.1.dataschema: https://example.org/schemas/b.json
            payload-contexts.1.context: /ldio/contexts/b.jsonld
      outputs:
        - name: Ldio:ConsoleOut
```
