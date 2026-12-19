package br.com.estudos.estudos.java.spring.boot.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

@Document(indexName = "controle-processamento-contratacoes")
public record StatusProcessamentoDocument(
		@Id String id,
		@Field(type = FieldType.Keyword) String eventId,
		@Field(type = FieldType.Keyword) String status,
		@Field(type = FieldType.Keyword) String action,
		int attempt,
		@Field(type = FieldType.Date) Instant occurredAt,
		@Field(type = FieldType.Keyword) String errorType) {

	public static StatusProcessamentoDocument from(StatusProcessamento status) {
		return new StatusProcessamentoDocument(
				status.transitionId(),
				status.eventId(),
				status.status(),
				status.action(),
				status.attempt(),
				status.occurredAt(),
				status.errorType());
	}
}
