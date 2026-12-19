package br.com.estudos.estudos.java.spring.boot.domain;

import java.time.Instant;

public record StatusProcessamento(
		String transitionId,
		String eventId,
		String status,
		String action,
		int attempt,
		Instant occurredAt,
		String errorType) {

	public static StatusProcessamento create(
			String eventId,
			String status,
			String action,
			int attempt,
			Throwable error) {
		return createWithErrorType(
				eventId,
				status,
				action,
				attempt,
				error == null ? null : error.getClass().getSimpleName());
	}

	public static StatusProcessamento createWithErrorType(
			String eventId,
			String status,
			String action,
			int attempt,
			String errorType) {
		String transitionId = eventId + "-" + attempt + "-" + action;
		return new StatusProcessamento(
				transitionId,
				eventId,
				status,
				action,
				attempt,
				Instant.now(),
				errorType);
	}
}
