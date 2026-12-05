package ldes.client.treenodesupplier.membersuppliers;

import org.openldes.ldi.VersionMaterialiser;
import ldes.client.treenodesupplier.domain.valueobject.SuppliedMember;
import org.apache.jena.query.Dataset;

/**
 * This is a decorator for the {@link MemberSupplier} which makes it possible to materialize the version objects to
 * state objects before supplying them.
 */
public class VersionMaterialisedMemberSupplier extends MemberSupplierDecorator {

	private final VersionMaterialiser versionMaterialiser;

	public VersionMaterialisedMemberSupplier(MemberSupplier memberSupplier, VersionMaterialiser versionMaterialiser) {
		super(memberSupplier);
		this.versionMaterialiser = versionMaterialiser;
	}

	/**
	 * Materializes the supplied member before returning them
	 *
	 * @return the materialized version of the provided base supplied member
	 */
	@Override
	public SuppliedMember get() {
		final SuppliedMember suppliedMember = super.get();
		final Dataset stateObject = versionMaterialiser.transform(suppliedMember.getDataset());
		return new SuppliedMember(suppliedMember.getId(), stateObject);
	}
}
