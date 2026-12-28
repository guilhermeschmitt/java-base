package br.com.guilherme.javabase.web.report;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Filhos do ticket, somados por subconsulta. */
@Getter
@Setter
@Entity
@Table(name = "report_work")
public class TicketWork extends ClientBaseId {

    private Long ticketId;

    private Integer minutes;
}
