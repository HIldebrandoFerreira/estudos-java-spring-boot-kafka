package br.com.estudos.estudos.java.spring.boot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.estudos.estudos.java.spring.boot.domain.Usuario;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class UsuarioServiceTests {

	private StringRedisTemplate redisTemplate;
	private MongoTemplate mongoTemplate;
	private ValueOperations<String, String> valueOperations;
	private UsuarioService usuarioService;

	@BeforeEach
	void setUp() {
		redisTemplate = mock(StringRedisTemplate.class);
		mongoTemplate = mock(MongoTemplate.class);
		valueOperations = mock(ValueOperations.class);
		ObjectMapper objectMapper = JsonMapper.builder().build();

		when(redisTemplate.opsForValue()).thenReturn(valueOperations);
		usuarioService = new UsuarioService(
				redisTemplate,
				mongoTemplate,
				objectMapper,
				Duration.ofHours(2));
	}

	@Test
	void buscaNoMongoEArmazenaNoCachePorDuasHorasQuandoNaoHaCache() {
		Usuario usuario = new Usuario("123", "Ana", "Silva", "Rua A", "11999990000");
		when(valueOperations.get(anyString())).thenReturn(null);
		when(mongoTemplate.findOne(
				org.mockito.ArgumentMatchers.any(),
				eq(Usuario.class),
				eq("usuarios"))).thenReturn(usuario);

		Usuario resultado = usuarioService.buscarPorDocumento("123");

		assertEquals(usuario, resultado);
		verify(valueOperations).set(anyString(), anyString(), eq(Duration.ofHours(2)));
	}

	@Test
	void devolveUsuarioDoCacheSemConsultarMongo() {
		Usuario usuario = new Usuario("123", "Ana", "Silva", "Rua A", "11999990000");
		when(valueOperations.get(anyString())).thenReturn(
				"{\"document\":\"123\",\"nome\":\"Ana\",\"sobrenome\":\"Silva\",\"endereco\":\"Rua A\",\"telefone\":\"11999990000\"}");

		Usuario resultado = usuarioService.buscarPorDocumento("123");

		assertEquals(usuario, resultado);
		verify(mongoTemplate, never()).findOne(
				org.mockito.ArgumentMatchers.any(),
				eq(Usuario.class),
				eq("usuarios"));
	}
}
