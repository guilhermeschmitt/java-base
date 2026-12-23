package br.com.guilherme.javabase.dto;

/** Item de um dropdown ({@code GET .../options}): so' o id e o nome, sem o resto do registro. */
public record OptionDto(Long id, String name) {
}
