package br.com.guilherme.javabase.criteria;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

/**
 * Entidades so' para gerar Q-classes com colecoes e tipos que o banco de teste nao tem. Ficam fora do pacote
 * escaneado pela aplicacao de teste.
 */
@Entity
@Searchable({ "doubleValue", "floatValue", "shortValue", "bigValue", "code", "labels", "items", "items.name", "items.parts.label",
        "items.extras.label",
        "tags.name", "tags.parts.label", "tags.extras.label", "parent.items.name", "parent.tags.name", "missing", "parent.missing" })
class Fixture {

    @Id
    Long id;

    Double doubleValue;

    Float floatValue;

    Short shortValue;

    BigInteger bigValue;

    UUID code;

    Instant syncedAt;

    @jakarta.persistence.ElementCollection
    List<String> labels;

    @OneToMany
    List<FixtureItem> items;

    @OneToMany
    Set<FixtureItem> tags;

    @ManyToOne
    Fixture parent;
}
