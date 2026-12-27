package br.com.guilherme.javabase.web;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import br.com.guilherme.javabase.criteria.Searchable;
import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.Setter;

/** Entidade com colecoes aninhadas: List e Set de {@link Shelf}, e as mesmas atras de um relacionamento. */
@Getter
@Setter
@Entity
@Searchable({ "name", "rows.listed.label", "rows.grouped.label", "boxes.listed.label", "boxes.grouped.label",
        "annex.boxes.name", "annex.boxes.grouped.label", "annex.boxes.listed.label", "annex.rows.listed.label" })
public class Depot extends ClientBaseId {

    private String name;

    @OneToMany(cascade = CascadeType.ALL)
    @JoinTable(name = "depot_rows")
    private List<Shelf> rows = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL)
    @JoinTable(name = "depot_boxes")
    private Set<Shelf> boxes = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    private Depot annex;
}
