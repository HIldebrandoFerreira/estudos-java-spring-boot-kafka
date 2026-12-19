package br.com.estudos.estudos.java.spring.boot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.estudos.estudos.java.spring.boot.domain.ContratacaoDocument;
import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import br.com.estudos.estudos.java.spring.boot.domain.Usuario;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;

class ContratacaoServiceTests {

	private static final String KEY_BASE64 = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

	@Test
	void encryptsPersonalDataBeforeSavingAndKeepsNonSensitiveFieldsReadable() {
		UsuarioService usuarioService = mock(UsuarioService.class);
		MongoTemplate mongoTemplate = mock(MongoTemplate.class);
		SensitiveDataEncryptionService encryptionService =
				new SensitiveDataEncryptionService(KEY_BASE64, "test-v1");
		Usuario usuario = new Usuario("12345678900", "Ana", "Silva", "Rua A", "11999990000");
		EventoContratacao evento = new EventoContratacao(
				"12345678900", "renovacao", "mensagem livre", LocalDate.parse("2026-12-15"));
		when(usuarioService.buscarPorDocumento(evento.document())).thenReturn(usuario);
		ContratacaoService contratacaoService =
				new ContratacaoService(usuarioService, mongoTemplate, encryptionService);

		contratacaoService.processar("event-1", evento);

		ArgumentCaptor<ContratacaoDocument> captor = ArgumentCaptor.forClass(ContratacaoDocument.class);
		verify(mongoTemplate).save(captor.capture(), eq("contratacoes"));
		ContratacaoDocument saved = captor.getValue();
		assertNotEquals(evento.document(), saved.document());
		assertNotEquals(evento.message(), saved.message());
		assertNotEquals(usuario.nome(), saved.nome());
		assertNotEquals(usuario.sobrenome(), saved.sobrenome());
		assertNotEquals(usuario.endereco(), saved.endereco());
		assertNotEquals(usuario.telefone(), saved.telefone());
		assertEquals("12345678900", encryptionService.decrypt("document", saved.document()));
		assertEquals("mensagem livre", encryptionService.decrypt("message", saved.message()));
		assertEquals("Ana", encryptionService.decrypt("nome", saved.nome()));
		assertEquals("Silva", encryptionService.decrypt("sobrenome", saved.sobrenome()));
		assertEquals("Rua A", encryptionService.decrypt("endereco", saved.endereco()));
		assertEquals("11999990000", encryptionService.decrypt("telefone", saved.telefone()));
		assertEquals("event-1", saved.eventId());
		assertEquals("renovacao", saved.notificationType());
		assertEquals(evento.eventDate(), saved.eventDate());
	}
}
