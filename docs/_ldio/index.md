---
title: The Linked Data Interactions Orchestrator
layout: home
nav_order: 0
---

# The Linked Data Interactions Orchestrator

A lightweight application maintained by the LDI team. Its creation came when a more lightweight alternative for [Apache NiFi] was needed.

## Docker Compose

The easiest way to start working with the LDIO is by using Docker. The image is located on the [Docker Hub](https://hub.docker.com/r/openldes/ldi-orchestrator/tags).

To set up your environment, start by creating a new folder dedicated to your LDIO project. Within this folder, create two files: a `docker-compose.yml` and a YAML configuration file.
The YAML file can be named according to your preference and can be added to the volume bindings pointing to the `ldio/application.yml` file.

To enable Swagger UI, debug logging, or monitoring, please follow the instructions provided below on how to incorporate them into the LDIO YAML configuration file.

***docker-compose.yml***:
````yaml
version: '3.3'
services:
  ldio-workbench:
    container_name: ldio-workbench
    image: ldes/ldi-orchestrator:2.4.0-SNAPSHOT
    volumes:
      - ./ldio.config.yml:/ldio/application.yml:ro
    ports:
      - "<port>:8080"
````

Once configured with the LDIO config, execute the command
````shell
docker compose up
````

{: .note }
> If any extra files are required for a processor (mapping/queries/...), you can add them in your volume binding  pointing to the ``ldio`` folder as follows:
>
> Note that the name given for the file can be whatever, as long as it is unique.
>
> ``- ./file.extension:/ldio/file.extension:ro``

{: .note }
> If any custom processors have been created, you can add the jars in your volume binding pointing to the ``ldio/lib`` folder as follows:
>
> Note that the name given for the jar file can be whatever, as long as it is unique.
>
> ``- <path to custom processor>:/ldio/lib/custom-processor.jar:ro``

## Enable swagger UI

To use the swagger UI on your own LDIO deployment you can add the below config,
and go to `<base-url>/v1/swagger`.

```yaml
springdoc:
  swagger-ui:
    path: /v1/swagger
```

## LDIO DEBUG Logging

To enable logging the input model for a 
* [LDIO Adapter](./ldio-adapters)
* [LDIO Transformer](./ldio-transformers)
* [LDIO Output](./ldio-outputs)

Make sure you 

* Add the following property in your application config:
    ````yaml
    logging:
        level:
            org.openldes: DEBUG
    ````
* Add the ```debug: true``` property to your transformer or output config.

## LDIO Logging & Monitoring

To provide a better insight in the workings in the LDIO, we expose a prometheus endpoint (`/actuator/prometheus`) that
encloses some metrics (with included tags):

* ldio_data_in_total: Number (Amount of items passed at the start of Transformer Pipeline)
  * pipeline: String (Refers to the pipeline name)
  * ldio_type: String (Refers to the LDIO Input Type of pipeline)
* ldio_data_out_total: Number (Amount of items passed at the end of Transformer Pipeline)
  * pipeline: String (Refers to the pipeline name)

To consult these metrics, make sure the prometheus endpoint is enabled by setting
the following setting:

````yaml
management:
  endpoints:
    web:
      exposure:
        include:
          - prometheus
````

[Apache NiFi]: https://nifi.apache.org/

## Named graphs

Members travel through a pipeline as RDF datasets, so a member can hold named graphs next to its default graph.
Not every component understands named graphs:

* Components that understand named graphs receive the whole member, named graphs included.
* Every other component receives the default graph of the member only. A warning is logged the first time this happens
  for that component, and the member's named graphs are not passed on beyond it.

Members without named graphs are processed exactly as before.

| Component                                                                         | Named graphs                                                                                                                       |
|:----------------------------------------------------------------------------------|:-----------------------------------------------------------------------------------------------------------------------------------|
| [RDF Adapter](./ldio-adapters/ldio-rdf-adapter)                                   | Kept when the content is in a quad format, such as TriG, N-Quads or JSON-LD                                                        |
| [Archive File In](./ldio-inputs)                                                  | Kept for files in a quad format, such as the `.trig` files that File Out writes                                                     |
| [SPARQL Construct](./ldio-transformers/ldio-sparql-construct)                     | The query can match the member's named graphs with `GRAPH`; see `keep-named-graphs` for named graphs in the result                  |
| [Skolemisation Transformer](./ldio-transformers/ldio-skolemisation-transformer)   | Kept; blank nodes are skolemised in every graph, including blank nodes that name a graph                                             |
| [Version Materializer](./ldio-transformers/ldio-version-materializer)             | Kept; version identifiers are replaced in subjects, objects and graph names                                                        |
| [Change Detection Filter](./ldio-transformers/ldio-change-detection-filter)       | Kept; the hash covers every graph                                                                                                   |
| [HTTP Enricher](./ldio-transformers/ldio-http-enricher)                           | Kept; request properties can be stated in any graph, and the response is added to the default graph                                 |
| [Console Out](./ldio-outputs/ldio-console-out), [HTTP Out](./ldio-outputs/ldio-http-out), [Kafka Out](./ldio-outputs/ldio-kafka-out), [AMQP Out](./ldio-outputs/ldio-amqp-out) | Written when the content type is a quad format, such as `application/trig`, `application/n-quads` or `application/ld+json`; other formats write the default graph only |
| File Out                                                                          | A member with named graphs is written as a `.trig` file                                                                              |
| [HTTP SPARQL Out](./ldio-outputs/ldio-http-sparql-out)                            | Every named graph is inserted in the graph with the same name; with `replacement.enabled`, that graph is dropped first               |
| [Repository Sink](./ldio-outputs/ldio-repository-sink)                            | Every named graph replaces the graph with the same name in the repository                                                           |
| [RDB Out](./ldio-outputs/ldio-rdb-out)                                            | The SELECT query can match the member's named graphs with `GRAPH`                                                                    |
| Other components                                                                  | Receive the default graph only                                                                                                      |
