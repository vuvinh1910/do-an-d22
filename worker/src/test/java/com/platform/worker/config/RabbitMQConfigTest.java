package com.platform.worker.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class RabbitMQConfigTest {

    @Test
    void configuresFullAmqpTopologyWithDlxAndResultQueue() {
        var config = new RabbitMQConfig();
        ReflectionTestUtils.setField(config, "exchangeName", "test.exchange");
        ReflectionTestUtils.setField(config, "dlxExchangeName", "test.exchange.dlx");
        ReflectionTestUtils.setField(config, "executionQueueName", "test.execution.queue");
        ReflectionTestUtils.setField(config, "executionDlqName", "test.execution.dlq");
        ReflectionTestUtils.setField(config, "executionRoutingKey", "test.execution.key");
        ReflectionTestUtils.setField(config, "executionDlkKey", "test.execution.dlk");
        ReflectionTestUtils.setField(config, "resultQueueName", "test.result.queue");
        ReflectionTestUtils.setField(config, "resultRoutingKey", "test.result.key");

        // 1. Core Exchange & Queue with DLX arguments
        DirectExchange exchange = config.exchange();
        assertEquals("test.exchange", exchange.getName());
        assertTrue(exchange.isDurable());

        Queue queue = config.executionQueue();
        assertEquals("test.execution.queue", queue.getName());
        assertTrue(queue.isDurable());
        assertEquals("test.exchange.dlx", queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("test.execution.dlk", queue.getArguments().get("x-dead-letter-routing-key"));

        Binding binding = config.executionBinding(queue, exchange);
        assertEquals("test.execution.key", binding.getRoutingKey());
        assertEquals("test.exchange", binding.getExchange());
        assertEquals("test.execution.queue", binding.getDestination());

        // 2. Result Queue
        Queue resultQueue = config.resultQueue();
        assertEquals("test.result.queue", resultQueue.getName());
        assertTrue(resultQueue.isDurable());

        Binding resultBinding = config.resultBinding(resultQueue, exchange);
        assertEquals("test.result.key", resultBinding.getRoutingKey());
        assertEquals("test.result.queue", resultBinding.getDestination());

        // 3. DLX & DLQ
        DirectExchange dlx = config.dlxExchange();
        assertEquals("test.exchange.dlx", dlx.getName());

        Queue dlq = config.executionDlq();
        assertEquals("test.execution.dlq", dlq.getName());

        Binding dlqBinding = config.executionDlqBinding(dlq, dlx);
        assertEquals("test.execution.dlk", dlqBinding.getRoutingKey());
        assertEquals("test.execution.dlq", dlqBinding.getDestination());

        // 4. Converter
        var converter = config.jackson2JsonMessageConverter(new ObjectMapper());
        assertNotNull(converter);
        assertInstanceOf(Jackson2JsonMessageConverter.class, converter);
    }

    @Test
    void deserializesBackendJobPayloadIgnoringForeignTypeIdHeader() {
        var config = new RabbitMQConfig();
        var mapper = new ObjectMapper();
        var converter = (Jackson2JsonMessageConverter) config.jackson2JsonMessageConverter(mapper);

        String json = """
                {
                  "jobId": "11111111-1111-1111-1111-111111111111",
                  "testRunId": "22222222-2222-2222-2222-222222222222",
                  "projectId": "33333333-3333-3333-3333-333333333333",
                  "environment": {
                    "id": "44444444-4444-4444-4444-444444444444",
                    "name": "Local",
                    "baseUrl": "http://localhost:8088",
                    "variables": {"token": "abc"}
                  },
                  "settings": {
                    "timeoutMs": 5000,
                    "maxRetries": 0,
                    "concurrency": 1,
                    "stopOnFirstFailure": false
                  },
                  "testCases": [
                    {
                      "id": "55555555-5555-5555-5555-555555555555",
                      "operationId": "getUsers",
                      "name": "GET /users",
                      "testType": "VALID",
                      "orderIndex": 1,
                      "request": {
                        "method": "GET",
                        "path": "/users",
                        "headers": {},
                        "pathParams": {},
                        "queryParams": {}
                      },
                      "assertions": [],
                      "extractions": []
                    }
                  ]
                }
                """;
        var props = new org.springframework.amqp.core.MessageProperties();
        props.setContentType(org.springframework.amqp.core.MessageProperties.CONTENT_TYPE_JSON);
        props.setHeader("__TypeId__", "com.platform.rabbitmq.model.JobPayload");
        props.setInferredArgumentType(com.platform.worker.model.TestExecutionJob.class);
        var message = new org.springframework.amqp.core.Message(json.getBytes(java.nio.charset.StandardCharsets.UTF_8), props);

        Object converted = converter.fromMessage(message);
        assertInstanceOf(com.platform.worker.model.TestExecutionJob.class, converted);
        var job = (com.platform.worker.model.TestExecutionJob) converted;
        assertEquals("http://localhost:8088", job.environment().baseUrl());
        assertEquals(1, job.testCases().size());
    }
}
