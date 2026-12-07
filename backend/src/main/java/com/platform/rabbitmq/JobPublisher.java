package com.platform.rabbitmq;

import com.platform.rabbitmq.model.JobPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JobPublisher {

    private static final Logger log = LoggerFactory.getLogger(JobPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    @Value("${app.rabbitmq.exchange:test.exchange}")
    private String exchangeName;

    @Value("${app.rabbitmq.routing-key.execution:test.execution.key}")
    private String executionRoutingKey;

    public JobPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishJob(JobPayload jobPayload) {
        log.info("Publishing TestExecutionJob: runId={}, jobId={}, testCasesCount={}",
                jobPayload.getTestRunId(), jobPayload.getJobId(),
                jobPayload.getTestCases() != null ? jobPayload.getTestCases().size() : 0);

        rabbitTemplate.convertAndSend(exchangeName, executionRoutingKey, jobPayload);
        log.info("Successfully published TestExecutionJob to exchange={}, routingKey={}",
                exchangeName, executionRoutingKey);
    }
}
