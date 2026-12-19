package br.com.estudos.estudos.java.spring.boot.service;

import br.com.estudos.estudos.java.spring.boot.domain.Usuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class UsuarioService {

	private static final String CACHE_KEY_PREFIX = "usuario:document:";

	private final StringRedisTemplate redisTemplate;
	private final MongoTemplate mongoTemplate;
	private final ObjectMapper objectMapper;
	private final Duration cacheTtl;

	public UsuarioService(
			StringRedisTemplate redisTemplate,
			MongoTemplate mongoTemplate,
			ObjectMapper objectMapper,
			@Value("${app.cache.usuario-ttl:PT2H}") Duration cacheTtl) {
		this.redisTemplate = redisTemplate;
		this.mongoTemplate = mongoTemplate;
		this.objectMapper = objectMapper;
		this.cacheTtl = cacheTtl;
	}

	public Usuario buscarPorDocumento(String document) {
		String cacheKey = CACHE_KEY_PREFIX + sha256(document);
		String cached = redisTemplate.opsForValue().get(cacheKey);
		if (cached != null) {
			return deserialize(cached);
		}

		Query query = Query.query(Criteria.where("document").is(document));
		Usuario usuario = mongoTemplate.findOne(query, Usuario.class, "usuarios");
		if (usuario == null) {
			throw new UsuarioNaoEncontradoException();
		}

		try {
			String serialized = objectMapper.writeValueAsString(usuario);
			redisTemplate.opsForValue().set(cacheKey, serialized, cacheTtl);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Nao foi possivel serializar os dados do usuario para o cache", exception);
		}
		return usuario;
	}

	private Usuario deserialize(String cached) {
		try {
			return objectMapper.readValue(cached, Usuario.class);
		} catch (JacksonException exception) {
			throw new IllegalStateException("Nao foi possivel ler os dados do usuario no cache", exception);
		}
	}

	private String sha256(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 nao esta disponivel", exception);
		}
	}

	public static class UsuarioNaoEncontradoException extends RuntimeException {

		public UsuarioNaoEncontradoException() {
			super("Usuario nao encontrado");
		}
	}
}
