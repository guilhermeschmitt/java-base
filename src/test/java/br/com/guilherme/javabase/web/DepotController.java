package br.com.guilherme.javabase.web;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;

@RestController
@RequestMapping("/depots")
public class DepotController extends BaseControllerImpl<NamedDto, NamedDto, NamedDto, Depot, Long, NamedDto> {

    public DepotController(final DepotService service, final DepotConverter converter) {
        super(service, converter, QDepot.depot);
    }
}
