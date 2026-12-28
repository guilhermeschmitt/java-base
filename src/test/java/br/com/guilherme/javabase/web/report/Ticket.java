package br.com.guilherme.javabase.web.report;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Registro principal do assunto de exemplo. */
@Getter
@Setter
@Entity
@Table(name = "report_tickets")
public class Ticket extends ClientBaseId {

    private String title;

    private String status;

    private BigDecimal cost;

    private Long categoryId;

    private Long ownerId;

    private Long departmentId;

    private Boolean urgent;

    private LocalDate dueDate;

    private LocalDateTime openedAt;

    private Instant closedAt;
}
