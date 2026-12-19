package br.com.estudos.estudos.java.spring.boot.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import br.com.estudos.estudos.java.spring.boot.domain.StatusProcessamento;
import br.com.estudos.estudos.java.spring.boot.service.ContratacaoService;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.retrytopic.RetryTopicHeaders;
import tools.jackson.databind.ObjectMapper;

class ContratacaoKafkaListenerTests {

	@Test
	void recordsRetryAttemptFromSpringKafkaHeader() {
		ObjectMapper objectMapper = mock(ObjectMapper.class);
		ContratacaoService contratacaoService = mock(ContratacaoService.class);
		StatusPublisher statusPublisher = mock(StatusPublisher.class);
		String eventId = "event-123";
		EventoContratacao evento = new EventoContratacao(
				"12345678900", "renovacao", "teste", LocalDate.parse("2026-12-15"));
		when(objectMapper.readValue("{}", EventoContratacao.class)).thenReturn(evento);
		doThrow(new IllegalStateException("falha de teste"))
				.when(contratacaoService).processar(eq(eventId), any(EventoContratacao.class));

		ContratacaoKafkaListener listener = new ContratacaoKafkaListener(
				objectMapper, contratacaoService, statusPublisher, "contratacoes", 3);
		ConsumerRecord<String, String> record = new ConsumerRecord<>(
				"contratacoes-retry", 0, 0, eventId, "{}");
		record.headers().add(
				RetryTopicHeaders.DEFAULT_HEADER_ATTEMPTS,
				ByteBuffer.allocate(Integer.BYTES).putInt(2).array());

		assertThrows(
				ContratacaoKafkaListener.ContratacaoProcessingException.class,
				() -> listener.consumir(record));

		ArgumentCaptor<StatusProcessamento> statusCaptor = ArgumentCaptor.forClass(StatusProcessamento.class);
		verify(statusPublisher).publicar(statusCaptor.capture());
		assertEquals("RETRY_QUEUED", statusCaptor.getValue().action());
		assertEquals(2, statusCaptor.getValue().attempt());
		assertEquals(eventId + "-2-RETRY_QUEUED", statusCaptor.getValue().transitionId());
	}

	@Test
	void recordsDltCauseFromSpringKafkaHeader() {
		StatusPublisher statusPublisher = mock(StatusPublisher.class);
		ContratacaoKafkaListener listener = new ContratacaoKafkaListener(
				mock(ObjectMapper.class),
				mock(ContratacaoService.class),
				statusPublisher,
				"contratacoes",
				3);
		ConsumerRecord<String, String> record = new ConsumerRecord<>(
				"contratacoes-dlt", 0, 0, "event-456", "{}");
		record.headers().add(
				KafkaHeaders.EXCEPTION_CAUSE_FQCN,
				"br.com.example.ContratacaoKafkaListener$ContratacaoProcessingException"
						.getBytes(StandardCharsets.UTF_8));

		listener.aoEnviarParaDlt(record);

		ArgumentCaptor<StatusProcessamento> statusCaptor = ArgumentCaptor.forClass(StatusProcessamento.class);
		verify(statusPublisher).publicar(statusCaptor.capture());
		assertEquals("SENT_TO_DLT", statusCaptor.getValue().action());
		assertEquals(3, statusCaptor.getValue().attempt());
		assertEquals("ContratacaoProcessingException", statusCaptor.getValue().errorType());
	}
}
