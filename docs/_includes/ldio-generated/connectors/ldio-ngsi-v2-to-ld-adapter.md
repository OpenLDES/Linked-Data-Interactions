<!-- Generated from the @LdioConnector declaration of Ldio:NgsiV2ToLdAdapter (org.openldes.ldio.LdioNgsiV2ToLdAdapterConnector). Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->

| Property          | Description                                      | Required | Default | Example                   | Supported values    |
|:------------------|:-------------------------------------------------|:---------|:--------|:--------------------------|:--------------------|
| _core-context_    | URI of a core json-ld context.                   | Yes      | N/A     | http://example.com/my-api | HTTP and HTTPS urls |
| _ld-context_      | URI of a custom json-ld context.                 | No       | N/A     | http://example.com/my-api | HTTP and HTTPS urls |
| _data-identifier_ | Identifier that points to data in provided json. | Yes      | N/A     | data                      | String              |
