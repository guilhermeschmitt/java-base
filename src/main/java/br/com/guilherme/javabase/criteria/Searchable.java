package br.com.guilherme.javabase.criteria;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Campos da entidade que a API aceita no filtro ({@code ?search=}) e na ordenacao ({@code ?sort=}); qualquer outro
 * responde 400. {@code id} e {@code active} valem sempre. Caminho em relacionamento e' escrito inteiro, como o
 * cliente envia (ex.: {@code "department.name"}). Sem a anotacao, so' {@code id} e {@code active} sao aceitos. Campo de senha e'
 * recusado em qualquer caso (ver {@link SearchableFields}).
 */
@Documented
@Inherited
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Searchable {

    String[] value();
}
