# LDIO external connector example

A connector built **outside** the LDI repository, used by the standard LDIO image through a volume mount.
See the [External Connectors](../../docs/_ldio/external-connectors.md) docs page for the explanation.

| Component                | Type        | Properties                              | What it does                                          |
|--------------------------|-------------|-----------------------------------------|-------------------------------------------------------|
| `Example:TagTransformer` | transformer | `tag` (required)                        | adds `<subject> ex:taggedBy "<tag>"` to every subject |
| `Example:TripleCountOut` | output      | `label` (optional, default `default`)   | logs the number of triples of every model             |

Both are declared with `@LdioConnector` (`TagTransformerConnector`, `TripleCountOutConnector`), so LDIO checks their
configuration when the pipeline is created: a missing `tag` fails the pipeline, the default `label` is filled in, and
an unknown property is logged as a warning.

The pipeline in `config/pipelines/example.yml` combines them with the built-in `Ldio:HttpIn`, `Ldio:RdfAdapter` and
`Ldio:ConsoleOut`.

## Layout

```
pom.xml                         standalone build, ldio-common as 'provided'
src/main/java/...               the components, plus one @LdioConnector configurator per component
src/main/resources/META-INF/spring/
  org.springframework.boot.autoconfigure.AutoConfiguration.imports   lists the @LdioConnector classes for LDIO
config/ldio.yml                 mounted as /ldio/application.yml
config/pipelines/example.yml    the pipeline
docker-compose.yml              builds the connector, runs LDIO with ./target/plugins mounted on /ldio/plugins
```

## Run it

1. Build LDI (from the repository root). This installs the `ldio-common` the connector compiles against and produces
   the jars the LDIO image is built from:

   ```shell
   mvn install -DskipTests
   ```

2. Start it (from this folder):

   ```shell
   docker compose up --build
   ```

   The `connector-build` service builds the jar with Maven into `./target/plugins`. The `ldio` service builds an
   `ldi-orchestrator:local` image from `.github/ldio.Dockerfile` and the jars of step 1, so LDIO runs the same version
   as this checkout (a published `openldes/ldi-orchestrator` image may not support `@LdioConnector` yet). Use
   `--build` again after rebuilding LDI.

3. Send data:

   ```shell
   curl -X POST http://localhost:8080/example -H 'Content-Type: text/turtle' \
     --data-binary '<https://example.com/thing/1> <https://example.com/ns#name> "one" .'
   ```

   The logs show `Example:TripleCountOut [from-plugins-folder] received model with 2 triples`, and the
   `Ldio:ConsoleOut` output contains the `taggedBy "external-connector"` triple added by the transformer.

| Variable           | Default                | Purpose                                                |
|--------------------|------------------------|--------------------------------------------------------|
| `LDIO_VERSION`     | `3.2.4-SNAPSHOT`       | `ldio-common` version to compile against (match the repository version) |
| `LDIO_PORT`        | `8080`                 | host port                                              |
| `MAVEN_REPOSITORY` | `~/.m2/repository`     | local Maven repository reused by the build container   |

> A local build of `ldio-application.jar` also bundles your own (git-ignored)
> `ldio-application/src/main/resources/application.yml`, including its pipelines. Those start next to the example
> pipeline. To ignore them, set `SPRING_CONFIG_LOCATION=file:/ldio/application.yml` on the `ldio` service.
