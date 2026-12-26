package br.com.guilherme.javabase.criteria;

import java.util.List;
import java.util.Set;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;

@Entity
class FixtureItem {

    @Id
    Long id;

    String name;

    String label;

    @OneToMany
    List<FixturePart> parts;

    @OneToMany
    Set<FixturePart> extras;
}
