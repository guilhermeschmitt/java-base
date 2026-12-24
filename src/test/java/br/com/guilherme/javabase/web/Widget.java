package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.criteria.Searchable;
import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;

/** Entidade com lista de campos pesquisaveis. */
@Getter
@Setter
@Entity
@Searchable({ "name", "owner", "owner.name", "owner.password" })
public class Widget extends ClientBaseId {

    private String name;

    private String secretNote;

    @ManyToOne(fetch = FetchType.LAZY)
    private Account owner;
}
