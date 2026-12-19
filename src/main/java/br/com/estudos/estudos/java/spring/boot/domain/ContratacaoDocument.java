package br.com.estudos.estudos.java.spring.boot.domain;

import java.time.Instant;
import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "contratacoes")
public record ContratacaoDocument(
		@Id String id,
		String eventId,
		String document,
		@Field("notification-type") String notificationType,
		String message,
		@Field("event-date") LocalDate eventDate,
		String nome,
		String sobrenome,
		String endereco,
		String telefone,
		Instant processedAt) {

	public static ContratacaoDocument from(String eventId, EventoContratacao evento, Usuario usuario) {
		return new ContratacaoDocument(
				eventId,
				eventId,
				evento.document(),
				evento.notificationType(),
				evento.message(),
				evento.eventDate(),
				usuario.nome(),
				usuario.sobrenome(),
				usuario.endereco(),
				usuario.telefone(),
				Instant.now());
	}
}
