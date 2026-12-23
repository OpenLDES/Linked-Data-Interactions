---
layout: default
parent: LDIO Transformers
title: Change Event Version Creator
---

# LDIO Change Event Version Creator

***Ldio:ChangeEventVersionCreator***

The LDIO Change Event Version Creator is a transformer that turns change events into versions of the changed objects.
A change event says what changed on an object: the attributes it has after a create, the old and new values of the
attributes after an update, or that the object was deleted. The transformer keeps the current state of every object and
applies each event to it. For every event that changes the state it emits one model: a version of the object, with
all the attributes the object has after the event.

It is meant to follow the [`Ldio:CloudEventsPayloadParser`](ldio-cloudevents-payload-parser), which delivers each event
as a model with the envelope (type, id, time) and the payload (the object and its changed attributes).

The component is generic: the IRIs it reads from an event are configurable, with defaults for events that use the
CloudEvents envelope vocabulary, the `generiek` vocabulary for the object identification and a `changefeeds` vocabulary
for the changed attributes.

## Input

An event model has these parts. The predicates are the defaults and can be changed in the [config](#config).

```turtle
@prefix ce:       <https://w3id.org/cloudevents#> .
@prefix generiek: <https://data.vlaanderen.be/ns/generiek#> .
@prefix cf:       <https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#> .
@prefix ex:       <https://example.org/ns#> .
@prefix xsd:      <http://www.w3.org/2001/XMLSchema#> .

# the envelope
[] ce:id "2" ;
   ce:type "org.example.thing.update.v1" ;
   ce:time "2026-01-02T00:00:00.2+01:00"^^xsd:dateTime .

# the payload
[] generiek:lokaleIdentificator "1" ;
   generiek:naamruimte "https://example.org/id/thing"^^xsd:anyURI ;
   generiek:versieIdentificator "2026-01-02T00:00:00+01:00" ;
   cf:attribuut [ a ex:status ;
                  cf:oudeWaarde <https://example.org/concept/a> ;
                  cf:nieuweWaarde <https://example.org/concept/b> ] .
```

An attribute is identified by its `rdf:type`. Its values are the objects of the new value predicate: IRIs, literals or
blank nodes (for example a geometry), whose descriptions are copied along.

## Output

One model per event that changes the state, with one version of the object:

```turtle
<https://example.org/id/thing/1/2026-01-02T00:00:00+01:00>
    dcterms:isVersionOf <https://example.org/id/thing/1> ;
    prov:generatedAtTime "2026-01-02T00:00:00.2+01:00"^^xsd:dateTime ;
    generiek:versieIdentificator "2026-01-02T00:00:00+01:00" ;
    generiek:lokaleIdentificator "1" ;
    ce:id "2" ;
    ex:status <https://example.org/concept/b> ;
    ex:label "X"@nl .
```

The class of every attribute becomes the predicate on the version, with the same IRI. That is why the classes in the input
example are written like properties (`ex:status`): the class only selects the attribute inside the pipeline. The version
has no `rdf:type`; a following [`Ldio:SparqlConstructTransformer`](ldio-sparql-construct) can add it and map the attributes to the target vocabulary.

The version has exactly one IRI as subject, and every blank node is referenced exactly once. The timestamp is typed
`xsd:dateTime`. This is the shape an [LDES Server](https://github.com/Informatievlaanderen/VSDS-LDESServer4J) event stream needs
when it is configured with `versionOfPath` `dcterms:isVersionOf` and `timestampPath` `prov:generatedAtTime`, and
version ingestion (it receives version objects, it does not create versions itself).

A delete becomes a version typed `as:Tombstone` with `as:deleted` (the time of the event). An LDES has no notion of
deletion, so consumers read this version as the deletion of the object.

## Rules

The kind of an event is the first capture group of `kind-pattern` on the event type. Events whose type does not match are
skipped.

- The object IRI is the namespace, a `/` and the object id. The version IRI is the object IRI, a `/` and the version id;
  with `event-id-in-version-iri: true` a `/` and the percent-encoded event id follow.
- **create:** the state of the object becomes the attributes of the event. A create on an existing object replaces its
  state, without a warning.
- **update:** every attribute in the event replaces the values of that attribute in the state. An empty new value (absent
  or an empty list) clears the attribute. The old value of the event is compared with the state; a difference is logged
  as a warning, and the update is applied anyway. An update without attributes gives a new version with the same
  attributes.
- **delete:** a tombstone version is emitted and the state is marked as deleted.
- **transform, events without a payload and unknown kinds:** no output (logged at debug level).
- **update or delete on an unknown or deleted object:** a warning is logged and there is no output.
- **Reused version id:** a feed's version id is normally unique per object, so this is not an expected case but a safety
  net for feeds that reuse one. A streaming component cannot replace a version it has already emitted, and an LDES
  Server keeps the first member for an IRI. When an event has the same version id as the last version of the object, the
  version IRI therefore uses the event time instead of the version id, and a warning is logged. The version id predicate
  of the version gets the event time as well, so it stays the last segment of the IRI and unique per object. Only the last version of the object is compared, so only a reuse in consecutive
  versions is caught, and events that also share their time are not kept apart. For a feed that gives several events of an
  object the same version id, set `event-id-in-version-iri: true`: every version then has its own IRI and keeps the version
  id of the event, and this rule does not apply.
- **Replays and order:** the state keeps the id of the last event applied to each object. An event with an id that is
  not higher than the stored one is skipped, so a replay after a restart does no harm. The ids are compared as numbers
  when both are integers; otherwise only an event with exactly the stored id is skipped.
- **Delivery:** the state is saved only after the following components accepted the version. With an output that
  fails loudly (for example `Ldio:HttpOut` with `continueOnFail: false`), a failed delivery is retried when the input
  reads the event again: the event is not skipped as a replay.
- **Failures:** when the state cannot be read or saved, the exception is not caught, so the event is not marked as done.
  With [`Ldio:CloudEventsHttpIn`](../ldio-inputs/ldio-cloudevents-http-in) the input logs the error, does not move its
  cursor and reads the same page again at every poll: the pipeline stalls on that event until the cause is fixed, it
  does not skip it.

### Correction events

A correction event corrects an earlier event. It is recognised by `correction-pattern` on the event type, the kind is
still taken from `kind-pattern`.

| Event                                                    | Result                                                                          |
|:---------------------------------------------------------|:--------------------------------------------------------------------------------|
| correction where the impacts-current-state value is not `true` | skipped (debug log), state unchanged                                       |
| `correction.transform`                                   | skipped, like a transform                                                       |
| `correction.create`                                      | applied as a create                                                             |
| `correction.update`, category `gemistEvent`              | applied as an update, the old value is compared with the state                  |
| `correction.update`, category `inhoudCorrectie`          | applied as an update, the faulty value is compared with the state (absent: expected empty) |
| `correction.delete`                                      | applied as a delete                                                             |
| missing or unknown category                              | skipped with a warning                                                          |

The categories `gemistEvent` (a missed event) and `inhoudCorrectie` (a content correction) are the category values of
the `changefeeds` vocabulary. They are fixed: only the predicate that holds the category is configurable.

A version of a content correction (`inhoudCorrectie`) also gets `prov:wasRevisionOf` the corrected version: the object
IRI, a `/` and the corrected version id. Its version id is the version id from the payload, or the event time when there
is none. If that equals the corrected version id, the event time is used, for the version IRI and the version id
predicate alike.

With `event-id-in-version-iri: true` the event time is never needed for this, and the link points at the version IRI with the
id of the corrected event (_corrected-event-predicate_). A content correction that does not name that event is applied without
the link, and a warning is logged.

## Config

All properties are optional. The properties with a `-predicate` suffix take an IRI.

| Property                          | Description                                                          | Default                                                                                   |
|:----------------------------------|:---------------------------------------------------------------------|:------------------------------------------------------------------------------------------|
| _event-type-predicate_            | The event type (envelope)                                            | `https://w3id.org/cloudevents#type`                                                       |
| _event-id-predicate_              | The event id (envelope)                                              | `https://w3id.org/cloudevents#id`                                                         |
| _event-time-predicate_            | The event time (envelope)                                            | `https://w3id.org/cloudevents#time`                                                       |
| _object-id-predicate_             | The local id of the changed object (payload)                         | `https://data.vlaanderen.be/ns/generiek#lokaleIdentificator`                              |
| _object-namespace-predicate_      | The namespace of the changed object (payload)                        | `https://data.vlaanderen.be/ns/generiek#naamruimte`                                       |
| _version-id-predicate_            | The version id of the changed object (payload)                       | `https://data.vlaanderen.be/ns/generiek#versieIdentificator`                              |
| _attributes-predicate_            | The list of changed attributes (payload)                             | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#attribuut`        |
| _old-value-predicate_             | The value of an attribute before the change                          | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#oudeWaarde`       |
| _new-value-predicate_             | The value of an attribute after the change                           | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#nieuweWaarde`     |
| _impacts-current-state-predicate_ | Whether a correction impacts the current state                       | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#invloedOpHuidigeToestand` |
| _correction-category-predicate_   | The category of a correction                                         | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#correctieCategorie` |
| _corrects-predicate_              | The node that describes what a correction corrects                   | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#correctie`        |
| _corrected-version-predicate_     | The version id of the corrected version, on the node above           | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#corrigeertTijdstip` |
| _corrected-event-predicate_       | The event id of the corrected event, on the same node; used with `event-id-in-version-iri` | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#corrigeertId` |
| _faulty-value-predicate_          | The faulty value an attribute had, for a content correction          | `https://implementatie.data.vlaanderen.be/ns/basisregisters/changefeeds#foutieveWaarde`   |
| _kind-pattern_                    | Regular expression on the event type; group 1 is the kind of the event (`create`, `update`, `delete` or `transform`). It must have at least one capture group. | `\.(create\|update\|delete\|transform)\.v\d+$` |
| _correction-pattern_              | Regular expression on the event type that recognises a correction event | `\.correction\.`                                                                       |
| _event-id-in-version-iri_         | Whether the version IRI ends with the event id, after the version id. Use it when several events of an object can have the same version id. | false |
| _state_                           | 'memory', 'sqlite' or 'postgres' to indicate how the state is persisted | memory                                                                                  |
| _keep-state_                      | Indicates if the state should be kept on shutdown (n/a for in memory state) | false                                                                                |

An invalid `kind-pattern` or `correction-pattern`, or a `kind-pattern` without a capture group, makes the pipeline fail
at start-up.

### Persistence

The state of every object is kept in memory, in SQLite or in PostgreSQL. It is stored per pipeline, so two pipelines can
share one database, and the table `change_event_object_state` has the pipeline name in its key. With `keep-state: false`
the tables of the persistence setup are recreated at start-up, so set `keep-state: true` to continue after a restart.

#### SQLite properties

| Property           | Description                                   | Required | Default | Example      | Supported values |
|:-------------------|:----------------------------------------------|:---------|:--------|:-------------|:-----------------|
| _sqlite.directory_ | Directory wherein the `.db` file can be saved | No       | .       | /ldio/sqlite | String           |

#### Postgres properties

| Property            | Description                                   | Required | Default | Example                                                        | Supported values |
|:--------------------|:----------------------------------------------|:---------|:--------|:---------------------------------------------------------------|:-----------------|
| _postgres.url_      | JDBC URL of the Postgres database             | No       | N/A     | jdbc:postgresql://test.postgres.database.azure.com:5432/sample | String           |
| _postgres.username_ | Username used to connect to Postgres database | No       | N/A     | myUsername@test                                                | String           |
| _postgres.password_ | Password used to connect to Postgres database | No       | N/A     | myPassword                                                     | String           |

{: .warning }
All SQL-backed components of one pipeline share the same database and tables. Use the same `keep-state` value on each
of them: a component with `keep-state: false` recreates the tables of the others at start-up, including the cursor of
[`Ldio:CloudEventsHttpIn`](../ldio-inputs/ldio-cloudevents-http-in). Use the same `state` for that input and this
transformer as well: with a persistent cursor and an in-memory state, the objects are unknown after a restart and their
updates and deletes are dropped.

```yaml
transformers:
  - name: Ldio:ChangeEventVersionCreator
    config:
      state: postgres
      keep-state: true
      postgres:
        url: jdbc:postgresql://localhost:5432/ldio
        username: postgres
        password: admin
```

## Example

A pipeline that reads a CloudEvents feed that arrives over HTTP, creates versions of the changed objects, maps them with
a SPARQL query and sends them to an LDES Server.

```yaml
orchestrator:
  pipelines:
    - name: change-events-to-ldes
      input:
        name: Ldio:CloudEventsHttpIn
        config:
          url: https://example.org/feed
          state: sqlite
          keep-state: true
          sqlite.directory: /ldio/sqlite
      transformers:
        - name: Ldio:CloudEventsPayloadParser
          config:
            payload-contexts.0.dataschema: https://example.org/schemas/thing.json
            payload-contexts.0.context: /ldio/contexts/thing.jsonld
        - name: Ldio:ChangeEventVersionCreator
          config:
            state: sqlite
            keep-state: true
            sqlite.directory: /ldio/sqlite
        - name: Ldio:SparqlConstructTransformer
          config:
            query: /ldio/sparql/thing.rq
      outputs:
        - name: Ldio:HttpOut
          config:
            endpoint: http://ldes-server:8080/thing/transform
            continueOnFail: false
```
