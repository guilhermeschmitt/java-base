package br.com.guilherme.javabase.web;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.service.BaseServiceImpl;

@Service
public class WidgetService extends BaseServiceImpl<Widget, Long> {

    public WidgetService(final WidgetRepository repository) {
        super(repository);
    }
}
