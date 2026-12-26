package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.domain.SimpleBaseId;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;

/** Ultimo nivel das colecoes aninhadas de {@link Depot}. */
@Getter
@Setter
@Entity
public class Leaf extends SimpleBaseId {

    private String label;

    // Identidade: o equals herdado compara id, active e auditoria, e um Set ficaria com um so' dos ainda nao salvos.
    @Override
    public boolean equals(final Object other) {
        return this == other;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }
}
