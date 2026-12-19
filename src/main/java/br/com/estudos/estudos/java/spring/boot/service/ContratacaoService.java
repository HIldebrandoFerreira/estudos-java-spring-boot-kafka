package br.com.estudos.estudos.java.spring.boot.service;

import br.com.estudos.estudos.java.spring.boot.domain.ContratacaoDocument;
import br.com.estudos.estudos.java.spring.boot.domain.EventoContratacao;
import br.com.estudos.estudos.java.spring.boot.domain.Usuario;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

@Service
public class ContratacaoService {

	private final UsuarioService usuarioService;
	private final MongoTemplate mongoTemplate;
	private final SensitiveDataEncryptionService encryptionService;

	public ContratacaoService(
			UsuarioService usuarioService,
			MongoTemplate mongoTemplate,
			SensitiveDataEncryptionService encryptionService) {
		this.usuarioService = usuarioService;
		this.mongoTemplate = mongoTemplate;
		this.encryptionService = encryptionService;
	}

	public void processar(String eventId, EventoContratacao evento) {
		Usuario usuario = usuarioService.buscarPorDocumento(evento.document());
		ContratacaoDocument contratacao = ContratacaoDocument.from(eventId, evento, usuario);
		contratacao = new ContratacaoDocument(
				contratacao.id(),
				contratacao.eventId(),
				encryptionService.encrypt("document", contratacao.document()),
				contratacao.notificationType(),
				encryptionService.encrypt("message", contratacao.message()),
				contratacao.eventDate(),
				encryptionService.encrypt("nome", contratacao.nome()),
				encryptionService.encrypt("sobrenome", contratacao.sobrenome()),
				encryptionService.encrypt("endereco", contratacao.endereco()),
				encryptionService.encrypt("telefone", contratacao.telefone()),
				contratacao.processedAt());
		mongoTemplate.save(contratacao, "contratacoes");
	}
}
