# LDIO external connector example

A connector built **outside** the LDI repository, used by the standard LDIO image through a volume mount.
See the [External Connectors](../../docs/_ldio/external-connectors.md) docs page for the explanation.

| Component                | Type        | What it does                                            |
|--------------------------|-------------|---------------------------------------------------------|
| `Example:TagTransformer` | transformer | adds `<subject> ex:taggedBy "<tag>"` to every subject   |
| `Example:TripleCountOut` | output      | logs the number of triples of every model               |

The pipeline in `config/pipelines/example.yml` combines them with the built-in `Ldio:HttpIn`, `Ldio:RdfAdapter` and
`Ldio:ConsoleOut`.

## Layout

```
pom.xml                         standalone build, ldio-common as 'provided'
src/main/java/...               the connector
src/main/resources/META-INF/spring/
  org.springframework.boot.autoconfigure.AutoConfiguration.imports   registers the connector with LDIO
config/ldio.yml                 mounted as /ldio/application.yml
config/pipelines/example.yml    the pipeline
docker-compose.yml              builds the connector, runs LDIO with ./target/plugins mounted on /ldio/plugins
validate.sh                     end-to-end check
```

## Run it

1. Build the LDIO image (from the repository root):

   ```shell
   mvn package -DskipTests
   docker build -f .github/ldio.Dockerfile -t ldio:local .
   ```

   or use a published image that has the `/ldio/plugins` folder: `LDIO_IMAGE=ldes/ldi-orchestrator:<version>`.

2. Start it (from this folder):

   ```shell
   docker compose up
   ```

   The `connector-build` service builds the jar with Maven into `./target/plugins`, then LDIO starts.

3. Send data:

   ```shell
   curl -X POST http://localhost:8080/example -H 'Content-Type: text/turtle' \
     --data-binary '<https://example.com/thing/1> <https://example.com/ns#name> "one" .'
   ```

   The logs show `Example:TripleCountOut [from-plugins-folder] received model with 2 triples`, and the
   `Ldio:ConsoleOut` output contains the `taggedBy "external-connector"` triple added by the transformer.

Or run everything, including the checks, with `./validate.sh`.

| Variable           | Default                | Purpose                                                |
|--------------------|------------------------|--------------------------------------------------------|
| `LDIO_IMAGE`       | `ldio:local`           | LDIO image to run                                      |
| `LDIO_VERSION`     | `3.2.4-SNAPSHOT`       | `ldio-common` version to compile against (match image) |
| `LDIO_PORT`        | `8080`                 | host port                                              |
| `MAVEN_REPOSITORY` | `~/.m2/repository`     | local Maven repository reused by the build container   |

> A local build of `ldio-application.jar` also bundles your own (git-ignored)
> `ldio-application/src/main/resources/application.yml`, including its pipelines. Those start next to the example
> pipeline. To ignore them, set `SPRING_CONFIG_LOCATION=file:/ldio/application.yml` on the `ldio` service.
