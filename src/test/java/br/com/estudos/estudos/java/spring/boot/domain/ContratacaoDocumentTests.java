package br.com.estudos.estudos.java.spring.boot.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ContratacaoDocumentTests {

	@Test
	void combinaEventoEUsuarioEmUmDocumentoPlano() {
		EventoContratacao evento = new EventoContratacao(
				"123",
				"renovacao",
				"renovacao de contrato",
				LocalDate.parse("2026-12-15"));
		Usuario usuario = new Usuario("123", "Ana", "Silva", "Rua A", "11999990000");

		ContratacaoDocument contratacao = ContratacaoDocument.from("event-1", evento, usuario);

		assertEquals("event-1", contratacao.id());
		assertEquals(evento.document(), contratacao.document());
		assertEquals(evento.notificationType(), contratacao.notificationType());
		assertEquals(usuario.nome(), contratacao.nome());
		assertEquals(usuario.sobrenome(), contratacao.sobrenome());
		assertEquals(usuario.endereco(), contratacao.endereco());
		assertEquals(usuario.telefone(), contratacao.telefone());
		assertEquals(evento.eventDate(), contratacao.eventDate());
	}
}
