package com.example.ldio;

import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.openldes.ldio.pipeline.creation.LdioTransformer;

import java.util.List;

/**
 * Example transformer: adds {@code <subject> ex:taggedBy "<tag>"} to every subject of the model.
 */
public class TagTransformer extends LdioTransformer {
	public static final String NAME = "Example:TagTransformer";
	public static final Property TAGGED_BY = ResourceFactory.createProperty("https://example.com/ns#taggedBy");

	private final String tag;

	public TagTransformer(String tag) {
		this.tag = tag;
	}

	@Override
	public void apply(Model model) {
		List<Resource> subjects = model.listSubjects().toList();
		subjects.forEach(subject -> model.add(subject, TAGGED_BY, tag));
		next(model);
	}
}
