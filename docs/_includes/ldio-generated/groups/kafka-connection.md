<!-- Generated from the @LdioPropertyGroup kafka-connection (org.openldes.ldio.config.KafkaConnectionPropertyGroup). Do not edit: change the annotation and run mvn verify -pl ldi-orchestrator/ldio-docs -Pgenerate-docs -->

| Property             | Description                                                         | Required | Default | Example        | Supported values        |
|:---------------------|:--------------------------------------------------------------------|:---------|:--------|:---------------|:------------------------|
| _bootstrap-servers_  | Comma separated list of uris of the bootstrap servers               | Yes      | N/A     | localhost:9012 | url                     |
| _security-protocol_  | Security protocol to be used to connect to the kafka broker         | No       | NO_AUTH | SASL_SSL_PLAIN | NO_AUTH, SASL_SSL_PLAIN |
| _sasl-jaas-user_     | Username used in the security protocol. Required for SASL_SSL_PLAIN | No       | N/A     | client         | String                  |
| _sasl-jaas-password_ | Password used in the security protocol. Required for SASL_SSL_PLAIN | No       | N/A     | secret         | String                  |
