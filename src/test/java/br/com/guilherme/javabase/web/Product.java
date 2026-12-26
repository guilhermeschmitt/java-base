package br.com.guilherme.javabase.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import br.com.guilherme.javabase.criteria.Searchable;
import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/** Entidade com um campo de cada tipo que o filtro entende e um nome unico por cliente no banco. */
@Getter
@Setter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = { "client_id", "name" }))
@Searchable({ "name", "category", "quantity", "price", "releasedOn", "publishedAt", "opensAt",
        "syncedAt", "featured", "status" })
public class Product extends ClientBaseId {

    private String name;

    private String category;

    private Integer quantity;

    private BigDecimal price;

    private LocalDate releasedOn;

    private LocalDateTime publishedAt;

    private LocalTime opensAt;

    private Instant syncedAt;

    private Boolean featured;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;
}
