package edu.rutmiit.enterprise.events;

public final class MessagingTopology {
    public static final String DOMAIN_EXCHANGE = "pets.domain.v1";
    public static final String AUDIT_QUEUE = "pets.audit.v1";
    public static final String AUDIT_DLQ = "pets.audit.dlq.v1";
    public static final String AUDIT_ROUTING_PATTERN = "pet.#";

    private MessagingTopology() {

    }
}