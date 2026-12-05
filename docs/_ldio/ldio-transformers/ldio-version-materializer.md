---
layout: default
parent: LDIO Transformers
title: Version Materializer
---

# LDIO Version Materializer

***Ldio:VersionMaterialiser***

The Version Materializer will transform a Version Object to a State Object.

It accepts RDF datasets and keeps named graphs. Version identifiers are replaced by their entity identifiers in
subjects, objects and graph names. For example, a payload graph named `ex:version1` becomes `ex:entity` when
`ex:version1 dct:isVersionOf ex:entity` is present. Other graph names, including blank graph names, are preserved.
Version links and delete markers can be stated in any graph.

With _restrict-to-members_, `tree:member` links select the members. For an already extracted member without these
links, the version subjects are used instead. The result includes each selected member's own graph and the
descriptions and graphs of referenced blank nodes; unrelated context is excluded.

The Java component exposes `Dataset transform(Dataset)` and implements `LdiDatasetOneToOneTransformer`.
Existing callers can continue to use `Model transform(Model)`, which treats the model as the default graph of a
dataset and returns the materialised default graph. The client supplier, LDIO transformer and NiFi processor use
the dataset method; NiFi requires a quad format such as TriG, N-Quads or JSON-LD to retain named graphs.

## Config

| Property              | Description                                                                                                        | Required | Default | Example                                | Supported values |
|:----------------------|:-------------------------------------------------------------------------------------------------------------------|:---------|:--------|:---------------------------------------|:-----------------|
| _versionOf-property_  | Property that points to the versionOfPath.                                                                         | Yes      | N/A     | "http://purl.org/dc/terms/isVersionOf" | String           |
| _restrict-to-members_ | Only returns the statements of the node containing the versionOf property, including potential nested blank nodes. | No       | false   | false                                  | true or false    |
| _versionDelete-property_ | Property that marks a version as a delete, as with `ldes:versionDeletePath`. Only used when _versionDelete-object_ is set. | No | "http://www.w3.org/1999/02/22-rdf-syntax-ns#type" | "http://www.w3.org/1999/02/22-rdf-syntax-ns#type" | String |
| _versionDelete-object_ | Object of _versionDelete-property_ that marks a version as a delete, as with `ldes:versionDeleteObject`. When not set, deletes are not recognised and every version materialises to a state. | No | N/A | "https://www.w3.org/ns/activitystreams#Delete" | String |

## Example

### Version Object

A version object is an entity that represents the state of an object at a specific point in time and associates it with
a unique identifier (member ID). This identifier serves as the subject within the context of the RDF data model.

An example would be:

```turtle
@prefix time: <http://www.w3.org/2006/time#> .
@prefix ex:   <http://example.org/> .
@prefix xsd: <http://www.w3.org/2001/XMLSchema#> .
@prefix dc: <http://purl.org/dc/terms/> .
@prefix prov: <http://www.w3.org/ns/prov#> .

<http://example.org/member#2024-01-01T13:00:00+01:00>
  a ex:Something ;
  ex:created [
    a time:Instant ;
    time:inXSDDateTimeStamp "2024-01-01T13:00:00+01:00"^^xsd:DateTime
  ] ;
  prov:generatedAtTime "2024-01-01T13:00:00+01:00"^^xsd:DateTime ;
  dc:isVersionOf <http://example.org/Something> ;
```

### State Object

For each version object, the transformer will generate a corresponding state object and remove all statements that include the versionOf predicate.

An example of the created state object by the previous version object would be:

```turtle
@prefix time: <http://www.w3.org/2006/time#> .
@prefix ex:   <http://example.org/> .
@prefix xsd: <http://www.w3.org/2001/XMLSchema#> .
@prefix prov: <http://www.w3.org/ns/prov#> .

<http://example.org/member>
  a ex:Something ;
  ex:created [
    a time:Instant ;
    time:inXSDDateTimeStamp "2023-08-18T13:08:00+01:00"^^xsd:DateTime
  ] .
  prov:generatedAtTime "2024-01-01T13:00:00+01:00"^^xsd:DateTime ;
```

### Configuration
The YAML configuration of this example would be as follows:

```yaml
transformers:
  - name: Ldio:VersionMaterialiser
    config:
      versionOf-property: http://purl.org/dc/terms/isVersionOf
```

## Deletes

LDES 1.0 lets a stream mark a version as a delete with `ldes:versionDeletePath` and `ldes:versionDeleteObject`.
When _versionDelete-object_ is set, a version with this marker materialises to an empty set of quads: its statements,
its own named graph, and descriptions and graphs of referenced blank nodes are left out. With _restrict-to-members_
enabled, a delete member therefore results in an empty dataset. Without it, only the context around the member is
kept. A delete marker on a nested resource that has no version link does not mark the enclosing member as deleted.

This is preliminary support: the empty model does not say which entity was deleted, so outputs do not remove a
previously written state yet. This is followed up in
[issue #69](https://github.com/OpenLDES/Linked-Data-Interactions/issues/69).

```yaml
transformers:
  - name: Ldio:VersionMaterialiser
    config:
      versionOf-property: http://purl.org/dc/terms/isVersionOf
      restrict-to-members: true
      versionDelete-object: https://www.w3.org/ns/activitystreams#Delete
```
