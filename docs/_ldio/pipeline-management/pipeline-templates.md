---
layout: default
parent: Pipeline Management
title: Pipeline Parameters and Templates
nav_order: 5
---

# Pipeline Parameters and Templates

Running the same flow for several customers or sources no longer needs a copy of the pipeline for each of them.
Store the definition once as a **template** with **parameters**, and create a pipeline from it per customer.

Parameters are resolved **once, when a pipeline is created**, never per message.

## Parameters

A pipeline declares its parameters under `parameters`: the parameter name with an optional default value.
A parameter without a default is **required**. Refer to a parameter as `{{name}}` in the pipeline `name`,
its `description` and any config value of the input, adapter, transformers and outputs.

```yaml
name: "members-{{customer}}"
description: "Member versions for {{customer}}"
parameters:
  customer:                       # required, no default
  ldes-server: "http://ldes-server:8080"
input:
  name: Ldio:KafkaIn
  config:
    bootstrap-servers: "kafka:9092"
    topics: "members.{{customer}}"
    group-id: "ldio-{{customer}}"
    content-type: application/n-quads
outputs:
  - name: Ldio:HttpOut
    config:
      endpoint: "{{ldes-server}}/{{customer}}-members"
```

Rules:

* Parameter names match `[a-zA-Z0-9_-]+`. No whitespace inside the braces.
* Every `{{name}}` must be declared in `parameters`. A declared parameter that is used nowhere gives a warning.
* Values are plain strings, inserted as they are.
* Parameters can't be used in component names or config keys.
* To write a literal `{{` (in a SPARQL query, for example), write `\{{`.
* Parameters are separate from `${...}` placeholders, which are still resolved from the application properties.

A pipeline with parameters can also be posted to `POST /admin/api/v1/pipeline`: parameters are then resolved with their
defaults, so every parameter needs one.

## Templates

A template is a pipeline definition with parameters, stored under its own name. Storing a template validates it
(parameters and component names) but starts no pipeline.

```yaml
# POST /admin/api/v1/pipeline-template
template: customer-members
pipeline:
  name: "members-{{customer}}"
  parameters:
    customer:
    ldes-server: "http://ldes-server:8080"
  input:
    name: Ldio:KafkaIn
    config:
      topics: "members.{{customer}}"
      group-id: "ldio-{{customer}}"
    adapter:
      name: Ldio:RdfAdapter
  outputs:
    - name: Ldio:HttpOut
      config:
        endpoint: "{{ldes-server}}/{{customer}}-members"
```

Create a pipeline from a template by posting only the parameter values, in JSON or YAML:

```yaml
# POST /admin/api/v1/pipeline-template/customer-members
customer: globex
ldes-server: "http://ldes-server-eu:8080"   # overrides the default
```

Missing required values and values for parameters the template doesn't declare are rejected, all reported at once.
Components can't be overridden: every pipeline from one template has the same shape.

{: .note }
When the input is a Kafka consumer, parameterise `group-id` as in the example. Pipelines that share a consumer group
split one topic's messages between them instead of each receiving all of them.

### Endpoints

| Method   | Path                                              | Purpose                                                                                     |
|----------|---------------------------------------------------|---------------------------------------------------------------------------------------------|
| `GET`    | `/admin/api/v1/pipeline-template`                 | List all templates                                                                          |
| `POST`   | `/admin/api/v1/pipeline-template`                 | Store a template. `409` if the name exists.                                                 |
| `POST`   | `/admin/api/v1/pipeline-template/{template-name}` | Create a pipeline from a template. `404` if the template is unknown, `409` if the pipeline exists. |
| `DELETE` | `/admin/api/v1/pipeline-template/{template-name}` | Delete a template. `409` while pipelines are linked to it; the response lists them.         |
| `GET`    | `/admin/api/v1/pipeline?view=by-template`         | Pipelines grouped under their template, plain pipelines as usual                            |
| `GET`    | `/admin/api/v1/pipeline/{pipeline}`               | One pipeline. For a linked pipeline: the template definition with its parameter values.    |

`GET /admin/api/v1/pipeline` shows a pipeline created from a template expanded, with two extra fields:
`template` and `parameters`.

There is no update endpoint. To change a template: delete its pipelines, delete and re-create the template, and
re-create the pipelines with the same parameters.

### Persistence

With `orchestrator.directory` set:

* templates are stored in `<orchestrator.directory>/templates/<template>.yml`;
* a pipeline created from a template is stored as a link only, its template and parameter values:

  ```yaml
  # members-acme.yml
  template: customer-members
  parameters:
    customer: acme
  ```

At every start, linked pipelines are expanded again from their template. A template file edited on disk therefore takes
effect for all its pipelines at the next restart; the startup log shows which template each pipeline was expanded from.
A linked pipeline whose template is missing is logged and skipped.

Without `orchestrator.directory`, templates are kept in memory and are lost on restart, like pipelines.
