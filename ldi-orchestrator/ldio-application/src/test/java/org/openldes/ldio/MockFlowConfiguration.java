package org.openldes.ldio;

import org.openldes.ldi.services.ComponentExecutor;
import org.openldes.ldi.types.LdiAdapter;
import org.openldes.ldi.types.LdiOutput;
import org.openldes.ldio.pipeline.creation.*;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MockFlowConfiguration {
	@Bean
	@Qualifier("dummyIn")
	public LdioInputConfigurator dummyIn() {
		return new DummyInConfigurator();
	}

	@Bean
	@Qualifier("dummyAdapt")
	public LdioConfigurator dummyAdapt() {
		return new DummyAdaptConfigurator();
	}

	@Bean
	@Qualifier("dummyTransform")
	public LdioTransformerConfigurator dummyTransform() {
		return new DummyTransformTransformerConfigurator();
	}

	@Bean
	@Qualifier("capturingTransform")
	public CapturingTransformerConfigurator capturingTransform() {
		return new CapturingTransformerConfigurator();
	}

	@Bean
	@Qualifier("dummyOut")
	public LdioConfigurator dummyOut() {
		return new DummyOutProcessorConfigurator();
	}

	static class DummyInConfigurator implements LdioInputConfigurator {

		@Override
		public LdioInput configure(LdiAdapter adapter,
		                           ComponentExecutor executor,
								   ApplicationEventPublisher applicationEventPublisher,
		                           ComponentProperties config) {
			return new DummyIn(executor, adapter, applicationEventPublisher);
		}

		@Override
		public boolean isAdapterRequired() {
			return true;
		}
	}

	static class DummyAdaptConfigurator implements LdioConfigurator {
		@Override
		public LdiAdapter configure(ComponentProperties properties) {
			return new DummyAdapt();
		}
	}

	static class DummyTransformTransformerConfigurator implements LdioTransformerConfigurator {

		@Override
		public LdioTransformer configure(ComponentProperties properties) {
			return new DummyTransform();
		}
	}

	/**
	 * Keeps the properties it was configured with, to check what a transformer sees at configuration time.
	 */
	public static class CapturingTransformerConfigurator implements LdioTransformerConfigurator {
		private ComponentProperties configuredWith;

		@Override
		public LdioTransformer configure(ComponentProperties properties) {
			configuredWith = new ComponentProperties(properties.getPipelineName(), "capturingTransform",
					new java.util.HashMap<>(properties.getConfig()));
			return new DummyTransform();
		}

		public ComponentProperties getConfiguredWith() {
			return configuredWith;
		}
	}

	static class DummyOutProcessorConfigurator implements LdioConfigurator {
		@Autowired
		MockVault mockVault;

		@Override
		public LdiOutput configure(ComponentProperties properties) {
			return new DummyOut(mockVault);
		}
	}

}
