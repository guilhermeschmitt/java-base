package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;

/** Entidade sem lista de campos pesquisaveis, com um hash de senha. */
@Getter
@Setter
@Entity
public class Account extends ClientBaseId {

    private String name;

    private String password;
}
