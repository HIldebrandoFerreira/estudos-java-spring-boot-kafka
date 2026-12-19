package br.com.estudos.estudos.java.spring.boot.api;

import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.Valid;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/contratacoes")
@Validated
public class ContratacaoController {

	private final KafkaTemplate<String, String> kafkaTemplate;
	private final ObjectMapper objectMapper;
	private final String inputTopic;

	public ContratacaoController(
			KafkaTemplate<String, String> kafkaTemplate,
			ObjectMapper objectMapper,
			@Value("${app.kafka.topic.input}") String inputTopic) {
		this.kafkaTemplate = kafkaTemplate;
		this.objectMapper = objectMapper;
		this.inputTopic = inputTopic;
	}

	@PostMapping
	public CompletableFuture<ResponseEntity<EventoRecebidoResponse>> publicar(
			@Valid @RequestBody EventoContratacao evento) {
		String eventId = UUID.randomUUID().toString();
		String payload;
		try {
			payload = objectMapper.writeValueAsString(evento);
		} catch (JacksonException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Evento invalido", exception);
		}

		return kafkaTemplate.send(inputTopic, eventId, payload)
				.thenApply(result -> ResponseEntity.accepted()
						.body(new EventoRecebidoResponse(eventId, "QUEUED")));
	}

	public record EventoRecebidoResponse(String eventId, String status) {
	}
}
