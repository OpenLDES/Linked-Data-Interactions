<!-- Generated from the @LdioConnector declaration of Ldio:RepositorySink (org.openldes.ldio.LdioRepositorySinkConnector). Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->

| Property        | Description                                                                                                     | Required | Default | Example                 | Supported values |
|:----------------|:----------------------------------------------------------------------------------------------------------------|:---------|:--------|:------------------------|:-----------------|
| _sparql-host_   | The url of the server hosting the repository                                                                    | Yes      | N/A     | http://repositoryServer | URL              |
| _repository-id_ | The rdf4j repository id                                                                                         | Yes      | N/A     | repoId                  | String           |
| _named-graph_   | If set, the triples will be written to this named graph                                                         | No       | N/A     | http://name             | Any valid IRI    |
| _batch-size_    | Number of members or models that will be committed at once                                                      | No       | 500     | 500                     | Integer          |
| _batch-timeout_ | If the batch size has not been reached within this number of milliseconds, the members will be committed anyway | No       | 120000  | 30000                   | Integer          |
