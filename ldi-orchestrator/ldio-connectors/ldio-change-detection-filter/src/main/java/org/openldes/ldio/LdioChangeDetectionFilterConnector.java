package org.openldes.ldio;

import org.openldes.ldi.ChangeDetectionFilter;
import org.openldes.ldi.repositories.HashedStateMemberRepository;
import org.openldes.ldio.config.HashedStateMemberRepositoryFactory;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.groups.StatePersistencePropertyGroup;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.openldes.ldio.pipeline.creation.LdioTransformerConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;

import static org.openldes.ldio.LdioChangeDetectionFilter.NAME;

@LdioConnector(
		name = NAME,
		type = ConnectorType.TRANSFORMER,
		description = "Ignores members whose state did not change since the last member with the same subject.",
		propertyGroups = StatePersistencePropertyGroup.class)
public class LdioChangeDetectionFilterConnector implements LdioTransformerConfigurator {

	@Override
	public LdioTransformer configure(ComponentProperties properties) {
		final HashedStateMemberRepository repository = HashedStateMemberRepositoryFactory.getHashedStateMemberRepository(properties);
		final ChangeDetectionFilter changeDetectionFilter = new ChangeDetectionFilter(repository);
		return new LdioChangeDetectionFilter(changeDetectionFilter);
	}
}
