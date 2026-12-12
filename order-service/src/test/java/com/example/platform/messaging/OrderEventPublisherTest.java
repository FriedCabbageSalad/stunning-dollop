package com.example.platform.order_service.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class OrderEventPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);

    private final OrderEventPublisher publisher = new OrderEventPublisher(kafka);

    @Test
    void sendsImmediatelyWhenNoTransactionIsActive() {
        UUID orderId = UUID.randomUUID();
        Object event = new Object();

        publisher.publishAfterCommit("topic", orderId, event);

        verify(kafka).send("topic", orderId.toString(), event);
    }

    @Test
    void waitsForCommitInsideATransaction() {
        UUID orderId = UUID.randomUUID();
        Object event = new Object();

        TransactionSynchronizationManager.initSynchronization();
        try {
            publisher.publishAfterCommit("topic", orderId, event);
            verifyNoInteractions(kafka);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            verify(kafka).send("topic", orderId.toString(), event);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}