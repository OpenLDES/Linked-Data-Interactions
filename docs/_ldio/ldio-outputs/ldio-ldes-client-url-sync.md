---
layout: default
parent: LDIO Outputs
title: LDES Client Url Sync
---

# LDIO LDES Client Url Sync

***Ldio:LdesClientUrlSync***

Applies access events to the urls of a running [LDES Client](../ldio-inputs/ldio-ldes-client) pipeline that has
`dynamic-urls` enabled, through its admin API.

| Event type     | Call on the target pipeline                                                           |
|:---------------|:--------------------------------------------------------------------------------------|
| _added-type_   | `POST /admin/api/v1/pipeline/{target}/ldes-client/urls` with `{"url": "<reference>"}` |
| _removed-type_ | `DELETE /admin/api/v1/pipeline/{target}/ldes-client/urls?url=<reference>`            |

The reference is the value of _reference-predicate_ on the event, passed on unchanged.
The output fails, and so halts its pipeline, on any other member or when the target does not answer with a 2xx status.

## Config

| Property              | Description                                                  | Required | Default                                    | Example                    | Supported values    |
|:----------------------|:-------------------------------------------------------------|:---------|:-------------------------------------------|:---------------------------|:--------------------|
| _target-pipeline_     | Name of the target `Ldio:LdesClient` pipeline.               | Yes      | N/A                                        | buckets                    | String              |
| _target-base-url_     | Base url of the LDIO instance that runs the target pipeline. | Yes      | N/A                                        | http://localhost:8080      | HTTP and HTTPS urls |
| _request-timeout_     | Maximum duration of one call to the target.                  | No       | PT30S                                      | PT1M                       | ISO 8601 duration   |
| _added-type_          | IRI of the event type that adds a url.                       | No       | https://w3id.org/ldes#EventStreamAdded     | https://example.org/Grant  | IRI                 |
| _removed-type_        | IRI of the event type that removes a url.                    | No       | https://w3id.org/ldes#EventStreamRemoved   | https://example.org/Revoke | IRI                 |
| _reference-predicate_ | IRI of the predicate that holds the url of an event.         | No       | https://w3id.org/ldes#reference        | https://example.org/bucket | IRI                 |

## Example

```yaml
outputs:
  - name: Ldio:LdesClientUrlSync
    config:
      target-pipeline: buckets
      target-base-url: http://localhost:8080
```
