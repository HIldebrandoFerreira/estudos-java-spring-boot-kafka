package br.com.estudos.estudos.java.spring.boot.domain;

public record Usuario(
		String document,
		String nome,
		String sobrenome,
		String endereco,
		String telefone) {
}
