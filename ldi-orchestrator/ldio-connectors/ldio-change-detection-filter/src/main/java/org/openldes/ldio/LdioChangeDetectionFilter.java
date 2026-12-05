package org.openldes.ldio;

import org.openldes.ldi.ChangeDetectionFilter;
import org.openldes.ldio.pipeline.creation.LdioTransformer;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.DatasetBridge;
import org.apache.jena.rdf.model.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LdioChangeDetectionFilter extends LdioTransformer {
	public static final String NAME = "Ldio:ChangeDetectionFilter";
	private static final Logger log = LoggerFactory.getLogger(LdioChangeDetectionFilter.class);
	private final ChangeDetectionFilter changeDetectionFilter;

	public LdioChangeDetectionFilter(ChangeDetectionFilter changeDetectionFilter) {
		this.changeDetectionFilter = changeDetectionFilter;
	}

	@Override
	public void apply(Model model) {
		final Model filteredModel = changeDetectionFilter.transform(model);
		if (filteredModel.isEmpty()) {
			log.atInfo().log("State member {} ignored: no changes detected", extractSubjectFromModel(model));
			return;
		}
		this.next(filteredModel);
	}

	@Override
	public void applyDataset(Dataset dataset) {
		final Dataset filteredDataset = changeDetectionFilter.transformDataset(dataset);
		if (filteredDataset.isEmpty()) {
			log.atInfo().log("State member {} ignored: no changes detected",
					extractSubjectFromModel(DatasetBridge.readOnlyUnion(dataset)));
			return;
		}
		this.nextDataset(filteredDataset);
	}

	public void shutdown() {
		changeDetectionFilter.close();
	}

	private String extractSubjectFromModel(Model model) {
		return model.listSubjects().filterDrop(Resource::isAnon).next().getURI();
	}
}
