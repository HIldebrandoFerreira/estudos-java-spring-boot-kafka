package br.com.estudos.estudos.java.spring.boot.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record EventoContratacao(
		@NotBlank String document,
		@NotBlank @JsonProperty("notification-type") String notificationType,
		@NotBlank String message,
		@NotNull @JsonProperty("event-date") LocalDate eventDate) {
}
