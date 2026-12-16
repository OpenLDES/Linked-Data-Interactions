package org.openldes.ldio.connector;

/**
 * Whether an input needs an adapter to turn its raw content into RDF models.
 */
public enum AdapterUsage {
	/** The pipeline must configure an adapter for this input. */
	REQUIRED,
	/** The input produces RDF models itself; a configured adapter is ignored. */
	NONE,
	/** Default: the connector is not an input. */
	NOT_APPLICABLE
}
