package org.openldes.ldio.catalog;

import org.openldes.ldio.connector.ConnectorDescriptor;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnectorRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping(path = "/admin/api/v1/catalog")
public class CatalogController implements OpenApiCatalogController {
	private final LdioConnectorRegistry registry;

	public CatalogController(LdioConnectorRegistry registry) {
		this.registry = registry;
	}

	@Override
	@GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
	public Object catalog(@RequestParam(name = "expanded", defaultValue = "false") boolean expanded) {
		if (expanded) {
			return new LdioExpandedCatalog(
					registry.descriptors(ConnectorType.INPUT),
					registry.descriptors(ConnectorType.ADAPTER),
					registry.descriptors(ConnectorType.TRANSFORMER),
					registry.descriptors(ConnectorType.OUTPUT));
		}
		return new LdioCatalog(
				registry.names(ConnectorType.INPUT),
				registry.names(ConnectorType.ADAPTER),
				registry.names(ConnectorType.TRANSFORMER),
				registry.names(ConnectorType.OUTPUT));
	}

	@Override
	@GetMapping(path = "/{name}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ConnectorDescriptor connector(@PathVariable("name") String name) {
		return registry.find(name)
				.map(LdioConnectorRegistry.RegisteredConnector::descriptor)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No LDIO component named \"%s\"".formatted(name)));
	}

	public record LdioCatalog(Set<String> inputs, Set<String> adapters, Set<String> transformers, Set<String> outputs) {
	}

	/**
	 * Same shape as {@link LdioCatalog}, with the full declaration of each component instead of only its name.
	 */
	public record LdioExpandedCatalog(List<ConnectorDescriptor> inputs, List<ConnectorDescriptor> adapters,
	                                  List<ConnectorDescriptor> transformers, List<ConnectorDescriptor> outputs) {
	}
}
