### LDIO Http Requester properties

{% include ldio-generated/groups/http-requester.md %}

The auth properties are only used with their `auth.type`: `auth.api-key` is required for `API_KEY`, and `auth.client-id`, `auth.client-secret` and `auth.token-endpoint` are required for `OAUTH2_CLIENT_CREDENTIALS`.

When retries are enabled, the following statuses are always retried, regardless of the configured statuses-to-retry:

- 429
- 5xx (500 and above)

A request that exceeds one of the timeouts fails with an error and is retried like any other connection error when retries are enabled.
Without a timeout, a server that accepts the connection but never answers would block the pipeline indefinitely.


<details>
    <summary>Example Http Requester config</summary>

<div markdown="1">
```yaml
      config:
        http:
          headers:
            - key: role
              value: developer
            - key: alt-role
              value: programmer
        auth:
          type: API_KEY
          api-key: my-secret
          api-key-header: x-api-key
        retries:
          enabled: true
          max: 10
          statuses-to-retry: 410,451
        rate-limit:
          enabled: true
          period: P1D
          limit: 1000
        timeouts:
          connect: PT10S
          socket: PT15M
```
</div>


</details>

