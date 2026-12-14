<!-- Generated from the @LdioConnector declaration of Ldio:HttpOut (org.openldes.ldio.LdioHttpOutConnector). Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->

| Property         | Description                                                                                               | Required | Default | Example                     | Supported values    |
|:-----------------|:----------------------------------------------------------------------------------------------------------|:---------|:--------|:----------------------------|:--------------------|
| _endpoint_       | Target url                                                                                                | Yes      | N/A     | http://example.com/endpoint | HTTP and HTTPS urls |
| _continueOnFail_ | Indicates if the pipeline continues when the target still answers with a non-2xx status after the retries | No       | true    | false                       | true or false       |
