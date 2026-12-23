---
layout: default
parent: LDIO Inputs
title: CloudEvents HTTP In
---

# LDIO CloudEvents HTTP In

***Ldio:CloudEventsHttpIn***

The LDIO CloudEvents HTTP In reads a feed of numbered pages of [CloudEvents](https://cloudevents.io/) and emits one RDF
model per event. It needs no adapter: each event is converted with a JSON-LD context for the CloudEvents envelope, in
which `data` is mapped with `"@type": "@json"`, so the payload arrives as a `ce:data` literal of datatype `rdf:JSON`. The
[CloudEvents Payload Parser](../ldio-transformers/ldio-cloudevents-payload-parser) can turn that payload into RDF.

A page is requested by adding the page parameter to the configured url (existing query parameters are kept), e.g.
`https://example.org/feed?pagina=1`. The body is a JSON array of events or one event
(`application/cloudevents-batch+json`, `application/cloudevents+json` or `application/json`).

## Paging and cursor

On every poll, the input fetches the page it is on. When the response header named in `page-complete-header` is `true`
(case-insensitive), also on a `304`, the page is closed and the input moves on to the next page at once. Otherwise the page is the last
one: the input stops and fetches the same page again at the next poll, with `If-None-Match` set to the last `ETag`; a
`304 Not Modified` means there is nothing new. A page beyond the end is an empty array.

A page without events that is marked complete is taken as the end of the feed for this poll: the input does not move
past it and logs a warning. This keeps a feed that marks every page beyond its end as complete from running the cursor
away; the page is fetched again at the next poll.

The input keeps a cursor per pipeline: the page, how many events of that page were already emitted and the last `ETag`.
When the last page has grown, only the new events are emitted. The cursor is saved after the events of a page are handed
to the pipeline, so delivery is at-least-once: after a crash, the events of the current page that were emitted but not
yet recorded are emitted again. On a restart, the input resumes from the stored cursor and ignores `start-page`. With
`state: memory`, or without `keep-state: true`, the cursor does not survive a restart.

A response other than 2xx or 304 is logged (after the retries of the HTTP requester); the cursor is left unchanged and
the page is fetched again at the next poll.

## Envelope context

The envelope context is taken from, in this order:

1. `envelope-context` in the config, if set;
2. the `Link` header of the response with `rel="http://www.w3.org/ns/json-ld#context"` (resolved against the page url;
   only http and https contexts are used). Only the first `Link` header line of the response is read: the context link
   must be in it, or `envelope-context` must be set;
3. none: the page is logged as not convertible, nothing is emitted and the cursor is left unchanged.

The contexts in `envelope-extra-contexts` are appended to it. When `envelope-context` is set, it is checked at start-up:
if it does not map `data` as `@json`, the pipeline is not created. A context from the `Link` header is checked on every
page: if it does not map `data` as `@json`, the page is logged as not convertible and nothing is emitted. Events that
contain JSON-LD keywords (such as `@context`) outside `data` are refused in the same way.

Contexts are only loaded over http(s): a context that refers to a `file:` or other-scheme context makes the page fail
in the same way. Contexts given as a file path or `file:` IRI in the config are read once at start-up. The operator
decides which feeds, and so which context hosts, the pipeline trusts.

## Config

| Property                    | Description                                                                                                  | Required | Default           | Example                                 | Supported values                                   |
|:----------------------------|:-------------------------------------------------------------------------------------------------------------|:---------|:------------------|:----------------------------------------|:---------------------------------------------------|
| _url_                       | URL of the feed, without the page parameter                                                                  | Yes      | N/A               | https://example.org/feed                | HTTP and HTTPS urls                                |
| _page-parameter_            | Name of the query parameter that holds the page number                                                       | No       | pagina            | page                                    | String                                             |
| _start-page_                | Page to start from when there is no stored cursor                                                            | No       | 1                 | 1                                       | Integer                                            |
| _page-complete-header_      | Response header that is `true` when the page is closed                                                       | No       | X-Page-Complete   | X-Page-Complete                         | String                                             |
| _interval_                  | Time between two polls                                                                                       | No       | PT1M              | PT30S                                   | ISO 8601 duration                                  |
| _envelope-context_          | Envelope context that overrides the `Link` header                                                            | No       | N/A               | https://example.org/context.jsonld      | URL, file path or inline JSON                      |
| _envelope-extra-contexts_   | Contexts appended to the envelope context                                                                    | No       | N/A               | file:///ldio/contexts/extensions.jsonld | List of URLs, file paths or inline JSON            |
| _max-jsonld-cache-capacity_ | Number of remote JSON-LD contexts kept in the cache                                                          | No       | 100               | 100                                     | Integer                                            |
| _state_                     | Where the cursor is stored                                                                                   | No       | memory            | sqlite                                  | 'memory', 'sqlite' or 'postgres'                   |
| _keep-state_                | Whether the cursor is kept when the pipeline or LDIO restarts                                                | No       | false             | true                                    | true or false                                      |
| _sqlite.directory_          | Directory of the SQLite database                                                                             | No       | .                 | /ldio/sqlite                            | Path                                               |
| _postgres.url_              | JDBC url of the Postgres database                                                                            | No[^1]   | N/A               | jdbc:postgresql://host:5432/ldio        | JDBC url                                           |
| _postgres.username_         | Username of the Postgres database                                                                            | No[^1]   | N/A               | admin                                   | String                                             |
| _postgres.password_         | Password of the Postgres database                                                                            | No[^1]   | N/A               | secret                                  | String                                             |

Authentication, retries and rate limiting are those of the shared LDIO HTTP requester, as for
[`Ldio:HttpInPoller`](ldio-http-in-poller): set `auth.type: API_KEY` with `auth.api-key` and `auth.api-key-header` to
send an API key with every page request.

{% include ldio-core/http-requester.md %}

## Example

```yaml
input:
  name: Ldio:CloudEventsHttpIn
  config:
    url: https://example.org/feeds/changes
    page-parameter: page
    interval: PT30S
    envelope-context: https://example.org/contexts/cloudevents.jsonld
    state: sqlite
    keep-state: true
    sqlite:
      directory: /ldio/sqlite
    auth:
      type: API_KEY
      api-key-header: x-api-key
      api-key: my-key
```

The cursor is stored in the table `cloudevents_cursor`, keyed by the pipeline name.

{: .warning }
All SQL-backed components of one pipeline share the same database and tables. Use the same `keep-state` value on each
of them: a component with `keep-state: false` recreates the tables of the others at start-up, including this cursor.
Use the same `state` and `keep-state` for this input and the
[Change Event Version Creator](../ldio-transformers/ldio-change-event-version-creator): with a persistent cursor and an
in-memory state, the objects are unknown after a restart and their updates are dropped as events on an unknown object.

## Pausing

When paused, this component stops polling. When resumed, it polls again at once and from then on every `interval`,
starting from its stored cursor.

----

[^1]: Required when `state` is `postgres`.
