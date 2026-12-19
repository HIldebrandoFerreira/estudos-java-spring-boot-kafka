package br.com.estudos.estudos.java.spring.boot.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfiguration {

	@Bean
	NewTopic contratacoesTopic(@Value("${app.kafka.topic.input}") String topic) {
		return TopicBuilder.name(topic).partitions(1).replicas(1).build();
	}

	@Bean
	NewTopic statusTopic(@Value("${app.kafka.topic.status}") String topic) {
		return TopicBuilder.name(topic).partitions(1).replicas(1).build();
	}
}
