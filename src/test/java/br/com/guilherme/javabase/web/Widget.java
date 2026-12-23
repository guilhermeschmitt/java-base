package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;

/**
 * So' existe para o Hibernate conhecer o filtro {@code clientFilter}, definido pelas entidades de cliente (sem
 * nenhuma, o interceptor falha). Nao e' consultada: nao ha' tabela.
 */
@Entity
class Widget extends ClientBaseId {
}
