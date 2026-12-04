---
layout: default
title: SPARQL Interactions Processors
parent: LDI NiFi Processors
---

# SPARQL Interactions Processors

The SPARQL Interactions Processors is a bundle of the [LDI SPARQL Construct](../../ldio/ldio-transformers/ldio-sparql-construct) and also a SPARQL SELECT Processor.

The SPARQL SELECT provides the option to query your dataset.

## Named graphs

When the data source format is a quad format, such as TriG, N-Quads or JSON-LD, the SPARQL CONSTRUCT, SELECT and ASK
processors query every graph of the flowfile, so their `WHERE` clause can match named graphs with `GRAPH`.

By default, the SPARQL CONSTRUCT processor sends every named graph in the result of the query as a separate flowfile,
together with the result's default graph. Set _Keep named graphs_ (`KEEP_NAMED_GRAPHS`) to `true` to send the result
as one flowfile that keeps its named graphs.

The archive file in and out, change detection, skolemisation, HTTP SPARQL out and RDF4J repository sink processors
also keep named graphs, as described for their [LDIO counterparts](../../ldio/#named-graphs). The other processors
read the default graph only.
