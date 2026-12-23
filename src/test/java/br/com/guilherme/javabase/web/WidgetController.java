package br.com.guilherme.javabase.web;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;

@RestController
@RequestMapping("/widgets")
public class WidgetController extends BaseControllerImpl<NamedDto, NamedDto, NamedDto, Widget, Long, NamedDto> {

    public WidgetController(final WidgetService service, final WidgetConverter converter) {
        super(service, converter, QWidget.widget);
    }
}
