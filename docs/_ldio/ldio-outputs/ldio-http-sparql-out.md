---
layout: default
parent: LDIO Outputs
title: HTTP Sparql Out
---

# HTTP Sparql Out

***Ldio:HttpSparqlOut***

The HTTP SPARQL Out component can be used to write data to a SPARQL host, with Virtuoso as the most common known one.

## Config

{% include ldio-generated/connectors/ldio-http-sparql-out.md %}

{% include ldio-core/http-requester.md %}

### Replacement

Replacement includes that all old nodes from certain subjects must be deleted before the new nodes with the same subject
can be inserted. \
By default, a delete query is constructed by the service that delete all nodes, including nested nodes to a level,
specified by the `replacement.depth` property, deep. If for some reason, the constructed delete query is not sufficient,
or the query is too complex, a custom delete query can be configured. This query will override the default query created 
by the service, which also mean the `replacement.depth` property will be ignored.

### Skolemisation

Not all sparql hosts can deal that well with blank nodes, therefore, those nodes can first be skolemised. However, to
skolemise nodes, a skolem domain is required, which can be set by the `skolemisation.skolemDomain` property, which
directly enables the service. More information about skolemisation can be found on
the [skolemisation-transformer page](./../ldio-transformers/ldio-skolemisation-transformer)
