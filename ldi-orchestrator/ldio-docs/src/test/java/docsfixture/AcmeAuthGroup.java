package docsfixture;

import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.LdioPropertyGroup;

@LdioPropertyGroup(id = "acme-auth", prefix = "acme-auth", properties =
@LdioProperty(name = "token", required = true, sensitive = true, description = "Access token.",
		supportedValues = "Any [Acme](https://acme.example) token"))
public final class AcmeAuthGroup {
	private AcmeAuthGroup() {
	}
}
