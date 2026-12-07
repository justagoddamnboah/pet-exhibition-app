package edu.rutmiit.enterprise.exhibition.service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import edu.rutmiit.enterprise.events.EventEnvelope;
import edu.rutmiit.enterprise.events.EventTypes;
import edu.rutmiit.enterprise.exhibition.domain.OutboxEventEntity;
import edu.rutmiit.enterprise.exhibition.domain.PetEntity;
import edu.rutmiit.enterprise.exhibition.repository.OutboxEventRepository;
import io.micrometer.tracing.Tracer;
import tools.jackson.databind.ObjectMapper;

@Component
public class PetCreatedEvents {
    private final OutboxEventRepository outbox;
    private final ObjectMapper json;
    private final Tracer tracer;

    public PetCreatedEvents(OutboxEventRepository outbox, ObjectMapper json, Tracer tracer) {
        this.outbox = outbox;
        this.json = json;
        this.tracer = tracer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(PetEntity pet) {
        String requestId = MDC.get("requestId");
        if (requestId == null) { 
            requestId = UUID.randomUUID().toString();
        }
        String sourceTrace = null;
        if (tracer.currentSpan() != null) {
            var context = tracer.currentSpan().context();
            sourceTrace = "00-" + context.traceId() + "-" + context.spanId()
                    + (Boolean.TRUE.equals(context.sampled()) ? "-01" : "-00");
        }
        Instant now = Instant.now();
        EventEnvelope event = new EventEnvelope(UUID.randomUUID(), EventTypes.PET_CREATED, "1.0", now,
                "pet/" + pet.getId(), requestId, sourceTrace,
                Map.of("petId", pet.getId().toString(),
                        "petName", pet.getPetName(),
                        "ageMonths", pet.getAgeMonths(),
                        "sex", pet.getSex(),
                        "species", pet.getSpecies(),
                        "breed", pet.getBreed(),
                        "ownerId", pet.getOwner().getId().toString()
                    )
        );
        outbox.save(new OutboxEventEntity(event.eventId(), event.eventType(), event.eventType(),
                json.writeValueAsString(event), now));
    }
}