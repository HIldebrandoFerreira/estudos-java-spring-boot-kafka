package br.com.estudos.estudos.java.spring.boot.messaging;

import br.com.estudos.estudos.java.spring.boot.domain.StatusProcessamento;
import br.com.estudos.estudos.java.spring.boot.domain.StatusProcessamentoDocument;
import jakarta.annotation.PostConstruct;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(prefix = "app.elasticsearch", name = "enabled", havingValue = "true", matchIfMissing = true)
public class StatusIndexListener {

	private static final String INDEX_NAME = "controle-processamento-contratacoes";

	private final ObjectMapper objectMapper;
	private final ElasticsearchOperations elasticsearchOperations;

	public StatusIndexListener(
			ObjectMapper objectMapper,
			ElasticsearchOperations elasticsearchOperations) {
		this.objectMapper = objectMapper;
		this.elasticsearchOperations = elasticsearchOperations;
	}

	@PostConstruct
	public void createIndexWithExplicitMappings() {
		IndexOperations indexOperations = elasticsearchOperations.indexOps(StatusProcessamentoDocument.class);
		if (!indexOperations.exists() && !indexOperations.createWithMapping()) {
			throw new IllegalStateException("Nao foi possivel criar o indice " + INDEX_NAME);
		}
	}

	@KafkaListener(
			topics = "${app.kafka.topic.status}",
			groupId = "${app.kafka.status-group-id:contratacoes-status-indexer}")
	public void indexar(String payload) {
		try {
			StatusProcessamento status = objectMapper.readValue(payload, StatusProcessamento.class);
			elasticsearchOperations.save(
					StatusProcessamentoDocument.from(status),
					IndexCoordinates.of(INDEX_NAME));
		} catch (JacksonException exception) {
			throw new IllegalArgumentException("Mensagem de status invalida", exception);
		}
	}
}
