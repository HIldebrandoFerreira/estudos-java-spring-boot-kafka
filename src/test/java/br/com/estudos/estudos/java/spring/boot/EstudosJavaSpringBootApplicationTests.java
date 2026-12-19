package br.com.estudos.estudos.java.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
		"spring.kafka.admin.auto-create=false",
		"spring.kafka.listener.auto-startup=false",
		"app.elasticsearch.enabled=false",
		"app.encryption.key-id=test-v1",
		"app.encryption.key-base64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
class EstudosJavaSpringBootApplicationTests {

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void contextLoads() {
	}

	@Test
	void mapsEventJsonPropertyNames() {
		String payload = """
				{
				  "document": "12345678900",
				  "notification-type": "renovação",
				  "message": "renovação automatica",
				  "event-date": "2026-12-15"
				}
				""";

		EventoContratacao evento = objectMapper.readValue(payload, EventoContratacao.class);

		assertEquals("12345678900", evento.document());
		assertEquals("renovação", evento.notificationType());
		assertEquals(LocalDate.parse("2026-12-15"), evento.eventDate());
	}
}
