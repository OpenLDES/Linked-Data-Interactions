---
layout: default
parent: LDIO Inputs
title: HTTP In Poller
---

# LDIO HTTP In Poller

***Ldio:HttpInPoller***

The LDIO Http In Poller is a basic Http Poller that will poll a target URL on a specified interval. 

## Config
### General properties

{% include ldio-generated/connectors/ldio-http-in-poller.md %}

Either _cron_ or _interval_ is required. The _interval_ property is deprecated: prefer _cron_. Cron schedules are in timezone UTC.

{% include ldio-core/http-requester.md %}

### Multiple urls
The Http In Poller supports polling multiple endpoints. Example configuration:

```yaml
name: Ldio:HttpInPoller
config:
  auth:
    type: API_KEY
    api-key: my-key
    api-key-header: X-API-Key
  url:
    - https://webhook.site/6cb49dd1-aa05-4e77-8870-f06903805b30
    - https://webhook.site/e8078b99-4b09-496d-baa8-8ba309dec6b6
  interval: PT3S
```

When using multiple endpoints, the other config (auth config, interval, etc.) applies to all endpoints.

## Pausing

When paused, this component will stop making any of the scheduled HTTP-calls.
When resumed, it will restart these calls as if the component had been restarted, meaning any configured periods will start counting from the moment the pipeline was resumed instead of when it was originally created.

