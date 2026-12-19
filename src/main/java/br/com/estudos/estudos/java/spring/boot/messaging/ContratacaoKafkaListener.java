package br.com.estudos.estudos.java.spring.boot.messaging;

import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import br.com.estudos.estudos.java.spring.boot.domain.StatusProcessamento;
import br.com.estudos.estudos.java.spring.boot.service.ContratacaoService;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.RetryTopicHeaders;
import org.springframework.kafka.retrytopic.TopicSuffixingStrategy;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ContratacaoKafkaListener {

	private static final Pattern RETRY_TOPIC_PATTERN = Pattern.compile("-retry-(\\d+)$");

	private final ObjectMapper objectMapper;
	private final ContratacaoService contratacaoService;
	private final StatusPublisher statusPublisher;
	private final String inputTopic;
	private final int maxAttempts;

	public ContratacaoKafkaListener(
			ObjectMapper objectMapper,
			ContratacaoService contratacaoService,
			StatusPublisher statusPublisher,
			@Value("${app.kafka.topic.input}") String inputTopic,
			@Value("${app.kafka.retry.attempts:3}") int maxAttempts) {
		this.objectMapper = objectMapper;
		this.contratacaoService = contratacaoService;
		this.statusPublisher = statusPublisher;
		this.inputTopic = inputTopic;
		this.maxAttempts = maxAttempts;
	}

	@RetryableTopic(
			attempts = "${app.kafka.retry.attempts:3}",
			backOff = @BackOff(delayString = "${app.kafka.retry.delay-ms:1000}"),
			retryTopicSuffix = "-retry",
			dltTopicSuffix = "-dlt",
			topicSuffixingStrategy = TopicSuffixingStrategy.SUFFIX_WITH_INDEX_VALUE)
	@KafkaListener(topics = "${app.kafka.topic.input}")
	public void consumir(ConsumerRecord<String, String> record) {
		String eventId = eventId(record);
		int attempt = attempt(record);
		if (!record.topic().equals(inputTopic)) {
			statusPublisher.publicar(StatusProcessamento.create(
					eventId, "FAILED", "RETRY_QUEUED", attempt, null));
		}

		try {
			EventoContratacao evento = objectMapper.readValue(record.value(), EventoContratacao.class);
			contratacaoService.processar(eventId, evento);
			statusPublisher.publicar(StatusProcessamento.create(
					eventId, "SUCCESS", "PROCESSED", attempt, null));
		} catch (RuntimeException exception) {
			throw new ContratacaoProcessingException("Falha ao processar evento de contratacao", exception);
		}
	}

	@DltHandler
	public void aoEnviarParaDlt(ConsumerRecord<String, String> record) {
		String eventId = eventId(record);
		String exceptionName = headerText(record, KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN);
		if (exceptionName == null) {
			exceptionName = headerText(record, KafkaHeaders.DLT_EXCEPTION_FQCN);
		}
		if (exceptionName == null) {
			exceptionName = headerText(record, KafkaHeaders.EXCEPTION_CAUSE_FQCN);
		}
		if (exceptionName == null) {
			exceptionName = headerText(record, KafkaHeaders.EXCEPTION_FQCN);
		}
		int separator = exceptionName == null
				? -1
				: Math.max(exceptionName.lastIndexOf('.'), exceptionName.lastIndexOf('$'));
		String errorType = exceptionName == null
				? "RetryAttemptsExhausted"
				: exceptionName.substring(separator + 1);
		statusPublisher.publicar(StatusProcessamento.createWithErrorType(
				eventId,
				"FAILED",
				"SENT_TO_DLT",
				maxAttempts,
				errorType));
	}

	private String eventId(ConsumerRecord<String, String> record) {
		if (record.key() != null && !record.key().isBlank()) {
			return record.key();
		}
		String originalTopic = headerText(record, KafkaHeaders.ORIGINAL_TOPIC);
		Integer originalPartition = headerInteger(record, KafkaHeaders.ORIGINAL_PARTITION);
		Long originalOffset = headerLong(record, KafkaHeaders.ORIGINAL_OFFSET);
		if (originalTopic != null && originalPartition != null && originalOffset != null) {
			return originalTopic + "-" + originalPartition + "-" + originalOffset;
		}
		return record.topic() + "-" + record.partition() + "-" + record.offset();
	}

	private int attempt(ConsumerRecord<String, String> record) {
		Integer retryAttempt = headerInteger(record, RetryTopicHeaders.DEFAULT_HEADER_ATTEMPTS);
		if (retryAttempt != null) {
			return retryAttempt;
		}
		Matcher matcher = RETRY_TOPIC_PATTERN.matcher(record.topic());
		if (!matcher.find()) {
			return 1;
		}
		return Integer.parseInt(matcher.group(1)) + 2;
	}

	private String headerText(ConsumerRecord<String, String> record, String name) {
		Header header = record.headers().lastHeader(name);
		return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
	}

	private Integer headerInteger(ConsumerRecord<String, String> record, String name) {
		Header header = record.headers().lastHeader(name);
		return header == null ? null : ByteBuffer.wrap(header.value()).getInt();
	}

	private Long headerLong(ConsumerRecord<String, String> record, String name) {
		Header header = record.headers().lastHeader(name);
		return header == null ? null : ByteBuffer.wrap(header.value()).getLong();
	}

	public static class ContratacaoProcessingException extends RuntimeException {

		public ContratacaoProcessingException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
