### RDF Writer Properties

{% include ldio-generated/groups/rdf-writer.md %}

<details>
    <summary>Example RDF Writer config</summary>

<div markdown="1">
Format as N-Quads:

```yaml
      config:
        rdf-writer:
          content-type: application/n-quads
```

Format as JSON-LD with given frame:

```yaml
      config:
        rdf-writer:
          content-type: application/ld+json
          frame: |
            {
              "@context": {"@vocab": "http://example.org/"},
              "@type": "Library",
              "contains": {
                "@type": "Book",
                "contains": {
                  "@type": "Chapter"
                }
              }
            }
```
</div>


</details>

