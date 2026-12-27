package br.com.guilherme.javabase.web;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import br.com.guilherme.javabase.domain.SimpleBaseId;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinTable;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.Setter;

/** Nivel do meio de {@link Depot}: uma List e um Set de folhas. */
@Getter
@Setter
@Entity
public class Shelf extends SimpleBaseId {

    private String name;

    @OneToMany(cascade = CascadeType.ALL)
    @JoinTable(name = "shelf_listed")
    private List<Leaf> listed = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL)
    @JoinTable(name = "shelf_grouped")
    private Set<Leaf> grouped = new LinkedHashSet<>();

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
