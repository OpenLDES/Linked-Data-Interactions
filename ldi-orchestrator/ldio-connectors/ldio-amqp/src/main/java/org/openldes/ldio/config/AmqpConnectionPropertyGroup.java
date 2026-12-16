package org.openldes.ldio.config;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;

/**
 * Connection properties shared by {@code Ldio:AmqpIn} and {@code Ldio:AmqpOut}.
 */
@LdioPropertyGroup(
		id = "amqp-connection",
		description = "Connection to the AMQP 1.0 queue",
		properties = {
				@LdioProperty(name = AmqpConfig.REMOTE_URL, required = true,
						description = "URI to AMQP queue",
						example = "amqp://server:61616",
						supportedValues = "In line with `" + AmqpConfig.REMOTE_URL_FORMAT + "` or `" + AmqpConfig.REMOTE_URL_WEBSOCKET_FORMAT + "`"),
				@LdioProperty(name = AmqpConfig.QUEUE, required = true,
						description = "Name of the queue",
						example = "quickstart-events"),
				@LdioProperty(name = AmqpConfig.USERNAME, required = true,
						description = "Username used in authentication",
						example = "client"),
				@LdioProperty(name = AmqpConfig.PASSWORD, required = true, sensitive = true,
						description = "Password used in the authentication",
						example = "secret")
		})
public final class AmqpConnectionPropertyGroup {
	private AmqpConnectionPropertyGroup() {
	}
}
