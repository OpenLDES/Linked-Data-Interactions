package org.openldes.ldio;

import org.openldes.ldi.rdf.formatter.LdiRdfWriter;
import org.openldes.ldi.types.LdiDatasetOutput;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.core.JmsTemplate;

import static org.openldes.ldio.config.AmqpConfig.CONTENT_TYPE_HEADER;

public class LdioAmqpOut implements LdiDatasetOutput {

    private static final Logger log = LoggerFactory.getLogger(LdioAmqpOut.class);

    public static final String NAME = "Ldio:AmqpOut";
    private final String queue;
    private final JmsTemplate jmsTemplate;
    private final String pipelineName;

    private final LdiRdfWriter rdfWriter;

    public LdioAmqpOut(String queue, JmsTemplate jmsTemplate, String pipelineName, LdiRdfWriter rdfWriter) {
        this.queue = queue;
        this.jmsTemplate = jmsTemplate;
        this.pipelineName = pipelineName;
        this.rdfWriter = rdfWriter;
    }

    @Override
    public void accept(Model model) {
        send(rdfWriter.write(model));
    }

    @Override
    public void acceptDataset(Dataset dataset) {
        send(rdfWriter.writeDataset(dataset));
    }

    private void send(String message) {
        logOutgoingRequest(message);
        jmsTemplate.convertAndSend(queue, message, msg -> {
            msg.setStringProperty(CONTENT_TYPE_HEADER, rdfWriter.getContentType());
            return msg;
        });
    }

    private void logOutgoingRequest(String message) {
        log.atDebug().log("Pipeline[{}]/Queue[{}]: Writing message to queue: {}", pipelineName, queue, message);
    }
}
