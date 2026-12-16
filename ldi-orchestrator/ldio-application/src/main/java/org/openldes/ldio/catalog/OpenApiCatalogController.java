package org.openldes.ldio.catalog;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.openldes.ldio.connector.ConnectorDescriptor;
import org.springframework.http.MediaType;

@Tag(name = "Catalog controller")
public interface OpenApiCatalogController {

    @ApiResponse(responseCode = "200", description = "All available components, grouped by type. By default only their names; "
            + "with expanded=true their full declaration (description, properties, ...), as returned by /catalog/{name}.", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(oneOf = {
                    CatalogController.LdioCatalog.class, CatalogController.LdioExpandedCatalog.class}))
    })
    @Operation(summary = "Get a list of all available components.")
    Object catalog(@Parameter(description = "Return the full declaration of each component instead of only its name.")
                   boolean expanded);

    @ApiResponse(responseCode = "200", description = "The declaration of the component: type, description and properties. "
            + "Components not declared with @LdioConnector only have a name and (when known) a type.", content = {
            @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ConnectorDescriptor.class))
    })
    @ApiResponse(responseCode = "404", description = "No component with this name is available.")
    @Operation(summary = "Get the declaration of a component, e.g. Ldio:HttpOut.")
    ConnectorDescriptor connector(String name);

}
