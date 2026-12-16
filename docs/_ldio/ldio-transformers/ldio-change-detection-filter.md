---
layout: default
parent: LDIO Transformers
title: Change Detection Filter
---

# LDIO Change Detection Filter

***Ldio:ChangeDetectionFilter***

The LDIO Change Detection Filter, which is in fact a transformer, keeps track of each member with the same subject if
the state has changed. If not, the member will be ignored, otherwise the member will be sent further through the
pipeline. This can come in handy when you do not want to spam your server for example with duplicate state objects.

**Flow of the Change Detection Filter**
```mermaid
flowchart LR
;
    PREV_TRANSFORMER[Previous transformer] --> State_Object((State\n object));
    State_Object --> FILTER(Change Detection\nFilter);
    FILTER --> HASH((Hashed\n model))
    HASH --> Filtering{Contains\n member with\n same subject and\n same hashed\n model?};
    Filtering -->|No| NEXT_TRANSFORMER[Next\n transformer];
    Filtering -->|Yes| Ignore[Ignore member];
```

## Config

{% include ldio-generated/groups/state-persistence.md %}

{: .note }
The `sqlite.directory` property only applies to the `sqlite` state, the `postgres` properties only to the `postgres`
state.
