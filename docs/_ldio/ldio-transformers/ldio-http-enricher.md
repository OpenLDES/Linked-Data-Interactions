---
layout: default
parent: LDIO Transformers
title: Http Enricher Transformer
---

# LDIO Http Enricher

***Ldio:HttpEnricher***

A transformer which allows to send a GET or POST HTTP request to a dynamic URL provided by the model.
The response is converted to linked data and added to the incoming model.

## Config

{% include ldio-generated/connectors/ldio-http-enricher.md %}

{% include ldio-core/http-requester.md %}

Note that all adapters are supported. When the adapter requires additional config, this can be added as seen below in
the example.

Example:

This example contains a JsonToLdAdapter which needs "core-context" as config.
At the bottom there is also "auth" config provided for the request executor.

```yaml
        - name: Ldio:HttpEnricher
          config:
            adapter:
              name: Ldio:JsonToLdAdapter
              config:
                core-context: file:///ldio/jsonld/observation.jsonld
            url-property-path: <http://example.org/url>
            header-property-path: <http://example.org/meta>/<http://example.org/headers>
            body-property-path: <http://example.org/meta>/<http://example.org/body>
            http-method-property-path: <http://example.org/meta>/<http://example.org/method>
            auth:
              type: API_KEY
              api-key: my-secret
              api-key-header: x-api-key
```
