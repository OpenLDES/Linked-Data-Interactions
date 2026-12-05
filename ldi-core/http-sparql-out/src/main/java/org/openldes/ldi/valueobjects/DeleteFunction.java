package org.openldes.ldi.valueobjects;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class DeleteFunction {
	private final String query;

	private DeleteFunction(String query) {
		this.query = query;
	}

	public Optional<String> createQueryForResources(List<String> subjects) {
		final String joinedSubjects = subjects.stream()
				.map("<%s>"::formatted)
				.collect(Collectors.joining(","));
		return Optional.ofNullable(query).map(q -> q.formatted(joinedSubjects));
	}

	public Optional<String> createQueryForResources(String... subjects) {
		return createQueryForResources(List.of(subjects));
	}

	/**
	 * @return true when existing data must be removed before new data is inserted
	 */
	public boolean isEnabled() {
		return query != null;
	}

	public static DeleteFunction empty() {
		return new DeleteFunction(null);
	}

	public static DeleteFunction ofQuery(String query) {
		return new DeleteFunction(query);
	}
}
