package org.openldes.ldio;

import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdiAzureBlobOut.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.OUTPUT,
		description = "Writes every member as a blob to an Azure Blob Storage container, named after the member id.",
		properties = {
				@LdioProperty(name = LdioAzureBlobOutConnector.PROPERTY_LANG,
						description = "Serialisation of the blobs. 'json' writes plain JSON, compacted with json-context-uri",
						defaultValue = LdioAzureBlobOutConnector.DEFAULT_OUTPUT_LANG,
						example = "turtle",
						supportedValues = "json, or any language name supported by [Apache Jena](https://jena.apache.org/documentation/io/rdf-output.html)"),
				@LdioProperty(name = LdioAzureBlobOutConnector.PROPERTY_STORAGE_ACCOUNT_NAME, required = true,
						description = "Name of the Azure storage account",
						example = "mystorageaccount"),
				@LdioProperty(name = LdioAzureBlobOutConnector.PROPERTY_CONNECTION_STRING, required = true, sensitive = true,
						description = "Connection string of the Azure storage account",
						example = "DefaultEndpointsProtocol=https;AccountName=...;AccountKey=..."),
				@LdioProperty(name = LdioAzureBlobOutConnector.PROPERTY_BLOB_CONTAINER, required = true,
						description = "Name of the blob container",
						example = "members"),
				@LdioProperty(name = LdioAzureBlobOutConnector.PROPERTY_JSON_CONTEXT_URI,
						description = "URI of the JSON-LD context used when lang is 'json'",
						example = "https://example.com/context.jsonld")
		})
public class LdioAzureBlobOutConnector implements LdioOutputConfigurator {
	public static final String PROPERTY_LANG = "lang";
	public static final String PROPERTY_STORAGE_ACCOUNT_NAME = "storage-account-name";
	public static final String PROPERTY_CONNECTION_STRING = "connection-string";
	public static final String PROPERTY_BLOB_CONTAINER = "blob-container";
	public static final String PROPERTY_JSON_CONTEXT_URI = "json-context-uri";
	static final String DEFAULT_OUTPUT_LANG = "n-quads";
	public static final String DEFAULT_JSON_CONTEXT_URI = "";

	@Override
	public LdiOutput configure(ComponentProperties properties) {
		String outputLanguage = properties.getOptionalProperty(PROPERTY_LANG)
				.orElse(DEFAULT_OUTPUT_LANG);
		String storageAccountName = properties.getProperty(PROPERTY_STORAGE_ACCOUNT_NAME);
		String connectionString = properties.getProperty(PROPERTY_CONNECTION_STRING);
		String blobContainer = properties.getProperty(PROPERTY_BLOB_CONTAINER);
		String jsonContextURI = properties.getOptionalProperty(PROPERTY_JSON_CONTEXT_URI)
				.orElse(DEFAULT_JSON_CONTEXT_URI);
		return new LdiAzureBlobOut(outputLanguage, storageAccountName, connectionString, blobContainer,
				jsonContextURI);
	}
}
