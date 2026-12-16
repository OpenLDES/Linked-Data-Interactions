---
layout: default
title: External Connectors
nav_order: 9
---

# External Connectors

LDIO can run connectors (inputs, adapters, transformers and outputs) that are built outside of this repository.
They are added to the standard LDIO Docker image with a volume mount: no custom image is needed.

A complete, runnable example (connector source, `docker-compose.yml` and a validation script) is available in
[`examples/ldio-external-connector`](https://github.com/openldes/Linked-Data-Interactions/tree/main/examples/ldio-external-connector).

## How it works

* At startup LDIO adds every jar in `/ldio/lib` (built-in connectors) **and** `/ldio/plugins` (external connectors) to
  its classpath.
* Each connector is a configurator class annotated with `@LdioConnector`. The annotation makes it a Spring bean whose
  **bean name is the component name** used in a pipeline, e.g. `Example:TripleCountOut`, and declares the
  connector's properties.
* When a pipeline is created, LDIO first checks the pipeline config against those declarations (missing required
  properties and invalid values fail the pipeline, unknown properties are logged as a warning, defaults are filled
  in), then looks up the configurator with that name and asks it to build the component.

## Writing a connector

### 1. Depend on `ldio-common`

Use the same version as the LDIO image you will run, and mark it `provided`: LDIO already ships it, together with
`ldi-api`, Spring, Jena, SLF4J, etc. Bundling those again can cause version conflicts.

````xml
<dependency>
    <groupId>org.openldes.ldi</groupId>
    <artifactId>ldio-common</artifactId>
    <version>${ldio.version}</version>
    <scope>provided</scope>
</dependency>
````

### 2. Implement the component

| Component type | Implement                                         | Annotated configurator implements | `type`                      |
|----------------|---------------------------------------------------|-----------------------------------|-----------------------------|
| Transformer    | extend `LdioTransformer` and call `next(model)`   | `LdioTransformerConfigurator`     | `ConnectorType.TRANSFORMER` |
| Output         | implement `LdiOutput`                             | `LdioOutputConfigurator`          | `ConnectorType.OUTPUT`      |
| Adapter        | implement `LdiAdapter`                            | `LdioAdapterConfigurator`         | `ConnectorType.ADAPTER`     |
| Input          | extend `LdioInput`                                | `LdioInputConfigurator`*          | `ConnectorType.INPUT`       |

\* `LdioInputConfigurator` has its own `configure(...)` signature, and inputs must also set `adapter`
(`AdapterUsage.REQUIRED` or `AdapterUsage.NONE`); see the built-in inputs (e.g. `ldio-http-in`) for an example.

Then declare the connector with `@LdioConnector` on its configurator:

````java
@LdioConnector(
		name = "Example:TripleCountOut",
		type = ConnectorType.OUTPUT,
		description = "Logs how many triples each model contains.",
		properties = @LdioProperty(name = "label", defaultValue = "default", example = "from-plugins-folder",
				description = "Label added to every log line."))
public class TripleCountOutConnector implements LdioOutputConfigurator {
	@Override
	public LdiComponent configure(ComponentProperties properties) {
		// The declared default is applied before configure() is called.
		return new TripleCountOut(properties.getProperty("label"));
	}
}
````

Each `@LdioProperty` can set a `type` (`STRING` by default; also e.g. `BOOLEAN`, `INTEGER`, `DURATION`, `URI`, `ENUM`
with `allowedValues`), `required`, `defaultValue`, `example` and `sensitive` (never shown in validation messages).
Shared sets of properties can be reused with `propertyGroups`.

{: .note }
> Use your own prefix for component names (e.g. `Acme:MyOutput`), never `Ldio:`, to avoid clashing with built-in
> components.

### 3. Register the connectors

List your `@LdioConnector` classes, one per line, in
`src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:

````text
com.example.ldio.TagTransformerConnector
com.example.ldio.TripleCountOutConnector
````

This lets LDIO find the connectors in any package (only built-in connectors under `org.openldes.ldio` are found by
component scanning).

### 4. Package it

* No dependencies of its own: a plain jar (`mvn package`) is enough.
* With third-party dependencies: build a fat jar, e.g. with the `maven-assembly-plugin` and the
  `jar-with-dependencies` descriptor. The `provided` dependencies are left out of it automatically.

## Running it

Mount a folder containing the connector jar(s) on `/ldio/plugins`:

````yaml
services:
  ldio:
    image: ldes/ldi-orchestrator:<version>
    volumes:
      - ./ldio.config.yml:/ldio/application.yml:ro
      - ./plugins:/ldio/plugins:ro
    ports:
      - "8080:8080"
````

{: .note }
> Images published before the `/ldio/plugins` folder was introduced only load `/ldio/lib`. For those, also override the
> start command so the folder is put on the classpath:
>
> ````yaml
>     command: ["java", "-cp", "ldio-application.jar", "-Dloader.path=lib/,plugins/", "-XX:-UseBASE64Intrinsics",
>               "org.springframework.boot.loader.PropertiesLauncher"]
> ````

The components can then be used in pipelines next to the built-in ones:

````yaml
name: example
input:
  name: Ldio:HttpIn
  adapter:
    name: Ldio:RdfAdapter
transformers:
  - name: Example:TagTransformer
    config:
      tag: external-connector
outputs:
  - name: Example:TripleCountOut
  - name: Ldio:ConsoleOut
````

{: .note }
> Do not mount a folder on `/ldio/lib`: that would hide the built-in connectors.
> Mounting a single jar into it (`- ./my-connector.jar:/ldio/lib/my-connector.jar:ro`) does work, also on images
> that predate the `/ldio/plugins` folder.

If a pipeline refers to a component that is not on the classpath (e.g. the jar is not mounted), the pipeline is not
created and LDIO logs `Invalid LDIO component in "<name>"`.

## Compatibility

External connectors are compiled against `ldio-common`, which has no separate API versioning. Rebuild and test the
connector against every LDIO version you upgrade to. All jars share a single classloader, so a connector should not
bundle libraries that LDIO already provides.
