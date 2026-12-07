package edu.rutmiit.enterprise.exhibition.config;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import edu.rutmiit.enterprise.events.MessagingTopology;

@Configuration
public class RabbitTopologyConfig {
    @Bean
    TopicExchange domainExchange() {
        return new TopicExchange(MessagingTopology.DOMAIN_EXCHANGE, true, false);
    }
}