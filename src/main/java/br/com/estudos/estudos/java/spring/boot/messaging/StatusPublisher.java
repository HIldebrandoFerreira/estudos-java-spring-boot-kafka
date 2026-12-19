package br.com.estudos.estudos.java.spring.boot.messaging;

import br.com.estudos.estudos.java.spring.boot.domain.StatusProcessamento;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class StatusPublisher {

	private final KafkaTemplate<String, String> kafkaTemplate;
	private final ObjectMapper objectMapper;
	private final String statusTopic;

	public StatusPublisher(
			KafkaTemplate<String, String> kafkaTemplate,
			ObjectMapper objectMapper,
			@Value("${app.kafka.topic.status}") String statusTopic) {
		this.kafkaTemplate = kafkaTemplate;
		this.objectMapper = objectMapper;
		this.statusTopic = statusTopic;
	}

	public void publicar(StatusProcessamento status) {
		try {
			String payload = objectMapper.writeValueAsString(status);
			kafkaTemplate.send(statusTopic, status.eventId(), payload).get(10, TimeUnit.SECONDS);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Nao foi possivel serializar o status do processamento", exception);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Publicacao do status foi interrompida", exception);
		} catch (ExecutionException | TimeoutException exception) {
			throw new IllegalStateException("Nao foi possivel publicar o status do processamento", exception);
		}
	}
}
