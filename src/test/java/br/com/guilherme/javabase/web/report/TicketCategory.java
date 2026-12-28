package br.com.guilherme.javabase.web.report;

import br.com.guilherme.javabase.domain.ClientBaseId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "report_categories")
public class TicketCategory extends ClientBaseId {

    private String name;
}
