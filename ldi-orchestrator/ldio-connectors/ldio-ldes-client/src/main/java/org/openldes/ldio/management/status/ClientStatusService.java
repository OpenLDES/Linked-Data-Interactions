package org.openldes.ldio.management.status;

import org.openldes.ldio.pipeline.creation.events.PipelineDeletedEvent;
import ldes.client.treenodesupplier.domain.valueobject.ClientStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class ClientStatusService {
	private final Map<String, ClientStatus> clientStatuses;
	private final Map<String, Runnable> retryActions = new ConcurrentHashMap<>();

	public ClientStatusService() {
		this.clientStatuses = new HashMap<>();
	}

	public void updateStatus(String pipelineId, ClientStatus status) {
		clientStatuses.put(pipelineId, status);
	}

	public List<ClientStatusTo> getClientStatuses() {
		return clientStatuses.entrySet()
				.stream()
				.map(entry -> new ClientStatusTo(entry.getKey(), entry.getValue()))
				.toList();
	}

	public Optional<ClientStatus> getClientStatus(String pipelineId) {
		return Optional.ofNullable(clientStatuses.get(pipelineId));
	}

	public void registerRetryAction(String pipelineId, Runnable retryAction) {
		retryActions.put(pipelineId, retryAction);
	}

	/**
	 * @return false when no LDES Client pipeline with that name is registered
	 */
	public boolean retryNow(String pipelineId) {
		Runnable retryAction = retryActions.get(pipelineId);
		if (retryAction == null) {
			return false;
		}
		retryAction.run();
		return true;
	}

	@EventListener
	public void pipelineDeletedEventHandler(PipelineDeletedEvent event) {
		clientStatuses.remove(event.pipelineId());
		retryActions.remove(event.pipelineId());
	}
}
