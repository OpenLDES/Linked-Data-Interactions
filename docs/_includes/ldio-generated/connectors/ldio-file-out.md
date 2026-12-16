<!-- Generated from the @LdioConnector declaration of Ldio:FileOut (org.openldes.ldio.LdioFileOutConnector). Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->

| Property           | Description                                                                                      | Required | Default | Example                                   | Supported values       |
|:-------------------|:-------------------------------------------------------------------------------------------------|:---------|:--------|:------------------------------------------|:-----------------------|
| _archive-root-dir_ | Root directory of the archive                                                                    | Yes      | N/A     | /ldio/archive                             | String                 |
| _timestamp-path_   | Property whose value is used as the timestamp of the model. Without it, the current time is used | No       | N/A     | http://www.w3.org/ns/prov#generatedAtTime | URI of an RDF property |
