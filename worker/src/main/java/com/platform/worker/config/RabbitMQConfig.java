package com.platform.worker.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình hạ tầng hàng đợi RabbitMQ (AMQP 0-9-1) cho dịch vụ Worker:
 * - Exchange chính (DirectExchange) định tuyến chính xác theo routing key vào hàng đợi thực thi.
 * - Dead-Letter Exchange (DLX) và Dead-Letter Queue (DLQ) để cô lập gói tin lỗi cấu trúc (poison pill),
 *   tránh làm kẹt hàng đợi chính và giúp Backend tự đổi trạng thái TestRun sang FAILED.
 * - Khai báo sẵn resultQueue để dễ mở rộng nếu sau này tách DB riêng giữa Backend và Worker.
 */
@Configuration
public class RabbitMQConfig {

    @Value("${app.rabbitmq.exchange:test.exchange}")
    private String exchangeName;

    @Value("${app.rabbitmq.exchange.dlx:test.exchange.dlx}")
    private String dlxExchangeName;

    @Value("${app.rabbitmq.queue.execution:test.execution.queue}")
    private String executionQueueName;

    @Value("${app.rabbitmq.queue.execution-dlq:test.execution.dlq}")
    private String executionDlqName;

    @Value("${app.rabbitmq.routing-key.execution:test.execution.key}")
    private String executionRoutingKey;

    @Value("${app.rabbitmq.routing-key.execution-dlk:test.execution.dlk}")
    private String executionDlkKey;

    @Value("${app.rabbitmq.queue.result:test.result.queue}")
    private String resultQueueName;

    @Value("${app.rabbitmq.routing-key.result:test.result.key}")
    private String resultRoutingKey;

    // --- Exchange chính và hàng đợi nhận công việc kiểm thử ---

    /** Khai báo DirectExchange bền vững (durable = true: không mất khi RabbitMQ khởi động lại; autoDelete = false). */
    @Bean
    public DirectExchange exchange() {
        return new DirectExchange(exchangeName, true, false);
    }

    /**
     * Hàng đợi chính test.execution.queue:
     * Gắn sẵn x-dead-letter-exchange và x-dead-letter-routing-key để mọi gói tin bị Worker từ chối (NACK, không requeue)
     * được RabbitMQ tự động đẩy sang hàng đợi lỗi test.execution.dlq.
     */
    @Bean
    public Queue executionQueue() {
        return QueueBuilder.durable(executionQueueName)
                .withArgument("x-dead-letter-exchange", dlxExchangeName)
                .withArgument("x-dead-letter-routing-key", executionDlkKey)
                .build();
    }

    /** Gắn hàng đợi thực thi vào Exchange chính theo khóa test.execution.key. */
    @Bean
    public Binding executionBinding(Queue executionQueue, DirectExchange exchange) {
        return BindingBuilder.bind(executionQueue).to(exchange).with(executionRoutingKey);
    }

    // --- Hàng đợi kết quả (dự phòng mở rộng khi tách luồng trả kết quả qua broker) ---

    @Bean
    public Queue resultQueue() {
        return QueueBuilder.durable(resultQueueName).build();
    }

    @Bean
    public Binding resultBinding(Queue resultQueue, DirectExchange exchange) {
        return BindingBuilder.bind(resultQueue).to(exchange).with(resultRoutingKey);
    }

    // --- Exchange lỗi (DLX) và Hàng đợi lỗi (DLQ) hứng các gói tin hỏng cấu trúc ---

    @Bean
    public DirectExchange dlxExchange() {
        return new DirectExchange(dlxExchangeName, true, false);
    }

    @Bean
    public Queue executionDlq() {
        return QueueBuilder.durable(executionDlqName).build();
    }

    @Bean
    public Binding executionDlqBinding(Queue executionDlq, DirectExchange dlxExchange) {
        return BindingBuilder.bind(executionDlq).to(dlxExchange).with(executionDlkKey);
    }

    /**
     * Bộ chuyển đổi JSON cho RabbitMQ.
     * Đặt TypePrecedence.INFERRED để Worker tự giải mã JSON dựa vào kiểu tham số (TestExecutionJob) của hàm nhận,
     * không phụ thuộc tên package Java của bên Backend gửi sang (giúp 2 dịch vụ tách rời hoàn toàn).
     */
    @Bean
    public MessageConverter jackson2JsonMessageConverter(ObjectMapper objectMapper) {
        var converter = new Jackson2JsonMessageConverter(objectMapper);
        var typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
