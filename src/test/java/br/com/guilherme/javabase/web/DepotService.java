package br.com.guilherme.javabase.web;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.service.BaseServiceImpl;

@Service
public class DepotService extends BaseServiceImpl<Depot, Long> {

    public DepotService(final DepotRepository repository) {
        super(repository);
    }
}
