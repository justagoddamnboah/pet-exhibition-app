package edu.rutmiit.enterprise.exhibition.service;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import edu.rutmiit.enterprise.exhibition.repository.OutboxEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

public class OutboxMetricsTest {
    @Test
    void scrapeReadsMemoryWhileScheduledPassRefreshesTheDatabaseSnapshot() {
        var repository = mock(OutboxEventRepository.class);
        var rabbit = mock(RabbitTemplate.class);
        var meters = new SimpleMeterRegistry();
        try {
            var relay = new OutboxRelay(repository, rabbit, ObservationRegistry.NOOP, meters);
            var count = meters.get("pets.outbox.pending").gauge();
            var age = meters.get("pets.outbox.oldest.age").gauge();
            assertThat(count.value()).isNaN();
            assertThat(age.value()).isNaN();
            verifyNoInteractions(repository, rabbit);

            when(repository.pending(any(Instant.class))).thenReturn(List.of());
            when(repository.oldestPending()).thenReturn(Instant.now().minusSeconds(10));
            when(repository.countByPublishedAtIsNull()).thenReturn(3L);
            relay.publishBatch();
            clearInvocations(repository);
            assertThat(count.value()).isEqualTo(3);
            assertThat(age.value()).isGreaterThanOrEqualTo(9.0);
            verifyNoInteractions(repository, rabbit);

            when(repository.oldestPending()).thenReturn(null);
            when(repository.countByPublishedAtIsNull()).thenReturn(0L);
            relay.publishBatch();
            clearInvocations(repository);
            assertThat(count.value()).isZero();
            assertThat(age.value()).isZero();
            verifyNoInteractions(repository, rabbit);
        } finally {
            meters.close();
        }
    }
}