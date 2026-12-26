package br.com.guilherme.javabase.criteria;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
class FixturePart {

    @Id
    Long id;

    String label;
}
