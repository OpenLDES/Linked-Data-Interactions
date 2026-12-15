---
layout: default
parent: LDIO Inputs
title: LDES Client
---

# LDIO LDES Client

The LDES Client is a component which can be used by data consumers to replicate and synchronize an LDES.  
When replication or synchronization is halted, the LDES Client is able to resume where it has stopped. More information
on how consumption of an LDES works can be
found [here](https://openldes.org/consumer/inputs/ldes-client).

## Processing fragments

One or more URLs need to be configured in the LDES Client. If more URLs are configured, they need to be part of the same
LDES.  
The configured fragments (URLs) will be processed and all relations will be added to the (non-persisted) queue.  
As long as the LDES Client runs, new fragments that need to be processed can be added to the queue.
The LDES Client will keep track of the mutable and immutable fragments it did already process. When an immutable
fragment that already has been processed is added to the queue, it will be ignored.

Mutable fragments usually have a `max-age` set in the Cache-control header. If this isn't the case, a default expiration
interval will be used to set an expiration date on the fragment.
When the `max-age` or default expiration interval of a fragment expires, the fragment will be put into the queue again
so that the LDES Client fetches it again.

### Processing members within fragments

The LDES Client keeps track of the processed members of mutable fragments, to make sure members are only processed once
within a fragment.
When the fragment is marked as immutable, and no members can be added anymore, the LDES Client will stop keeping track
of members processed within that fragment.

### Filtering

#### Exactly-once-filter

To have the possibility to filter out already received members, the "exactly-once-filter" can be enabled in
[configuration](#general-properties). The filter will check whether a member was already processed in other fragments.  
The IDs of all processed members will be remembered by the filter and when a duplicate member is processed, it will be
filtered out before sending it to the output of the Client.

Note that this filter can not be enabled with version materialisation.

#### Latest-state-filter

When version materialisation is enabled, state objects that does not represent the latest state can be filter out by
enabling the "latest-state-filter" in the [configuration](#version-materialisation-properties).

Both the versionOf and the timestamp of the version object members will be remembered by the filter. When a new member
with the same versionOf and a timestamp that is before or equal to the latest remembered timestamp, the member will be
filtered out. When a member is processed that has a later timestamp than the last remembered member, that last
remembered member will be overwritten and the new member will be processed.

_Flow of the Latest State Filter_

```mermaid
flowchart LR
;
    CLIENT[LDIO LDES Client] --> Version_Object((Version\n object));
    Version_Object --> Latest_State_Filter(Latest State\nFilter);
    Latest_State_Filter --> Filtering{Newer then\n last processed\n member?};
    Filtering -->|Yes| Version_Materialiser(Version\nMaterialiser);
    Version_Materialiser --> State_Object((State\n object));
    State_Object --> Sender[Ldio Sender];
    Filtering ---->|No| Ignore[Ignore member];
```

{: .note }
This Latest State Filter is only available for the version materialiser within the LDIO LDES Client, not for the
transformer component

### Persistence strategies

The Client offers different ways to persist state of the processed members:

| Strategy     | Description                                                 | Advantages                                                                                                        | Disadvantages                                                                                                                                        |
|:-------------|:------------------------------------------------------------|:------------------------------------------------------------------------------------------------------------------|:-----------------------------------------------------------------------------------------------------------------------------------------------------|
| _Memory_     | Store the state of members in the memory of the LDES Client | {::nomarkdown}<ul><li>Fastest processing</li><li>Easiest setup</li></ul>{:/}                                      | {::nomarkdown}<ul><li>Not suitable for large datasets (>500k), heap will overflow</li><li>State is lost when the client stops/restarts</li></ul>{:/} |
| _SQLite_     | A SQLite database is used to store state of members         | {::nomarkdown}<ul><li>Easy setup</li><li>State is not lost between runs</li></ul>{:/}                             | {::nomarkdown}<ul><li>Slowest processing**</li></ul>{:/}                                                                                             |
| _PostgreSQL_ | A PostgreSQL database is used to store state of the members | {::nomarkdown}<ul><li>Fastest processing for larger datasets</li><li>State is not lost between runs</li></ul>{:/} | {::nomarkdown}<ul><li>Database is needed</li></ul>{:/}                                                                                               |

** We use a transaction for every processed record and SQLite is limited by the
CPU ([source](https://www.sqlite.org/faq.html#q19)).

## Config

### General properties

| Property              | Description                                                                                                                                 | Required | Default     | Example                                   | Supported values                                                                                                        |
|:----------------------|:--------------------------------------------------------------------------------------------------------------------------------------------|:---------|:------------|:------------------------------------------|:------------------------------------------------------------------------------------------------------------------------|
| _urls_                | List of URLs of the LDES data sources                                                                                                       | Yes      | N/A         | http://localhost:8080/my-ldes             | HTTP and HTTPS URLs                                                                                                     |
| _source-format_       | The 'Content-Type' that should be requested to the server                                                                                   | No       | text/turtle | application/n-quads                       | Any type supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-input.html#determining-the-rdf-syntax) |
| _state_               | 'memory', 'sqlite' or 'postgres' to indicate how the state should be persisted                                                              | No       | memory      | sqlite                                    | 'memory', 'sqlite' or 'postgres'                                                                                        |
| _keep-state_          | Indicates if the state should be persisted on shutdown (n/a for in memory states)                                                           | No       | false       | false                                     | true or false                                                                                                           |
| _enable-exactly-once_ | Indicates whether a member must be sent exactly once or at least once                                                                       | No       | true        | true                                      | true or false                                                                                                           |

{: .note }
The default `source-format` is `text/turtle`, as this RDF format supports relative URIs. However, if relative URIs are
not used, `application/n-quads` or even the binary format `application/rdf+protobuf` are better options, as these
formats are faster to parse.

{: .note }
Setting the keep-state property to `true` makes it so that the state can not be deleted through the pipeline-management
api

### Dynamic URLs properties

See [Adding and removing URLs at runtime](#adding-and-removing-urls-at-runtime).

| Property            | Description                                                                                                                 | Required | Default | Example | Supported values                                                        |
|:--------------------|:----------------------------------------------------------------------------------------------------------------------------|:---------|:--------|:--------|:------------------------------------------------------------------------|
| _dynamic-urls_      | Enables the endpoints to list, add and remove URLs of the running client                                                   | No       | false   | true    | true or false                                                           |
| _await-new-urls_    | When no fragment is left to process, the client waits for new URLs instead of shutting down the pipeline                   | No       | false   | true    | true or false                                                           |
| _url-check-timeout_ | Maximum duration of the check that runs before a URL is added, redirects included. Also used as connect and socket timeout. | No       | PT5S    | PT10S   | Any positive [ISO 8601 duration](https://en.wikipedia.org/wiki/ISO_8601#Durations) |

### Version materialisation properties

| Property                              | Description                                                                           | Required | Default                              | Example                              | Supported values |
|:--------------------------------------|:--------------------------------------------------------------------------------------|:---------|:-------------------------------------|:-------------------------------------|:-----------------|
| _materialisation.enabled_             | Indicates if the client should return state-objects (true) or version-objects (false) | No       | false                                | true                                 | true or false    |
| _materialisation.enable-latest-state_ | Indicates whether all state or only the latest state must be sent                     | No       | true                                 | false                                | true or false    |

{% include ldio-core/http-requester.md %}

### SQLite properties

| Property           | Description                                   | Required | Default | Example      | Supported values |
|:-------------------|:----------------------------------------------|:---------|:--------|:-------------|:-----------------|
| _sqlite.directory_ | Directory wherein the `.db` file can be saved | No       | N/A     | /ldio/sqlite | String           |

### Postgres properties

| Property            | Description                                   | Required | Default | Example                                                        | Supported values |
|:--------------------|:----------------------------------------------|:---------|:--------|:---------------------------------------------------------------|:-----------------|
| _postgres.url_      | JDBC URL of the Postgres database             | No       | N/A     | jdbc:postgresql://test.postgres.database.azure.com:5432/sample | String           |
| _postgres.username_ | Username used to connect to Postgres database | No       | N/A     | myUsername@test                                                | String           |
| _postgres.password_ | Password used to connect to Postgres database | No       | N/A     | myPassword                                                     | String           |

### Configuration Examples

```yaml
  input:
    name: Ldio:LdesClient
    config:
      urls:
        - http://localhost:8080/my-ldes
      sourceFormat: text/turtle
      materialisation:
        enabled: true
      retries:
        enabled: true
      auth:
        type: OAUTH2_CLIENT_CREDENTIALS
        client-id: clientId
        client-secret: secret
        token-endpoint: http://localhost:8000/token
```

```yaml
  input:
    name: Ldio:LdesClient
    config:
      urls:
        - http://localhost:8080/my-ldes
      sourceFormat: text/turtle
      retries:
        enabled: true
      state: postgres
      postgres:
        url: jdbc:postgresql://test.postgres.database.azure.com:5432/sample
        username: myUsername@test
        password: myPassword
```

```yaml
  input:
    name: Ldio:LdesClient
    config:
      urls:
        - https://example.org/ldes?bucket=2026-11
      dynamic-urls: true
      await-new-urls: true
      url-check-timeout: PT5S
```

## Adding and removing URLs at runtime

With `dynamic-urls: true`, URLs can be added to and removed from a running LDES Client, without restarting the
pipeline. A typical use is an LDES with reference fragmentation, where a client reads only some buckets: it adds a
bucket when it becomes available and removes it when it is no longer needed.

The configured `urls` and the URLs added at runtime are the _starting URLs_ of the client. Every fragment that the client
discovers through the relations of a fragment belongs to the same starting URL as that fragment.

| Method   | Path                                                       | Description                                                                                                                                                                                                                                                                            |
|:---------|:-----------------------------------------------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `GET`    | `/admin/api/v1/pipeline/{pipeline}/ldes-client/urls`       | Lists the starting URLs, each with the status of its fragment: `NOT_VISITED`, `MUTABLE_AND_ACTIVE`, `IMMUTABLE_WITH_UNPROCESSED_MEMBERS`, `IMMUTABLE_WITHOUT_UNPROCESSED_MEMBERS` or `REMOVED`.                                                                                       |
| `POST`   | `/admin/api/v1/pipeline/{pipeline}/ldes-client/urls`       | Adds a starting URL. Body: `{"url": "https://example.org/ldes?bucket=2026-12"}`. The URL is resolved first, within `url-check-timeout`. Returns `202` with the resolved URL, `200` if it is already an active starting URL, `400` if it is not an absolute http(s) URL, and `422` if it does not resolve. |
| `DELETE` | `/admin/api/v1/pipeline/{pipeline}/ldes-client/urls?url=…` | Removes a starting URL, given exactly as `GET` lists it (URL-encoded). Returns `202`, `200` if it was already removed, and `404` if it is not a starting URL.                                                                                                                         |

All three endpoints return `404` when no running `Ldio:LdesClient` pipeline with `dynamic-urls: true` exists by that
name.

- **Adding.** The client fetches the new URL before its next fragment, also while it waits for a mutable fragment.
  Adding a fragment that the client already discovered from another starting URL makes it a starting URL itself.
- **Removing.** The starting URL, and every fragment discovered from it, are no longer fetched. For example, removing
  `/ldes?bucket=x` also stops `/ldes?bucket=x&page=512` from being fetched. Their state is kept with status `REMOVED`, so
  a relation from another fragment does not bring them back. Members that were already fetched are still sent to the
  pipeline.
- **Adding a removed URL again.** The URL and the fragments discovered from it are fetched again from the start. Without
  the exactly-once filter, their members are sent again.
- **Waiting.** Without `await-new-urls`, the pipeline shuts down when no fragment is left to process, as before. With
  `await-new-urls: true`, the client waits for new URLs instead, with client status `COMPLETED`.
- **Pausing.** A pause takes effect once the client has fetched its next member. A paused client applies changes when
  it resumes. A client that is still waiting for a new member of a mutable fragment, keeps fetching and applies changes
  until that member arrives.
- **State.** With `state: sqlite` or `state: postgres`, the added and removed URLs are stored with the rest of the state.
  Once state exists, the configured `urls` are not read again on restart, so the `GET` endpoint shows the stored state,
  which can differ from the YAML. State that an older version of the client stored has no starting URLs: its fragments
  cannot be listed or removed.

The metrics `ldio_ldes_client_urls_added`, `ldio_ldes_client_urls_removed`, `ldio_ldes_client_urls_rejected` and
`ldio_ldes_client_urls_active` count the URL changes per pipeline.

{: .note }
All starting URLs must belong to the same LDES. The client does not check this yet.

## Pausing the LDES Client

- When paused, the LDES Client will stop processing the current fragment and will not request new fragments from the
  server.
- When resumed, the LDES Client will continue processing the fragment where it has stopped and it will request new
  fragments form the server.
