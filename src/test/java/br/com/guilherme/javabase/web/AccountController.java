package br.com.guilherme.javabase.web;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;
import br.com.guilherme.javabase.controller.ControllerMethodsCore;

@RestController
@RequestMapping("/accounts")
public class AccountController extends BaseControllerImpl<NamedDto, NamedDto, NamedDto, Account, Long, NamedDto> {

    public AccountController(final AccountService service, final AccountConverter converter) {
        super(service, converter, QAccount.account);
        getBloquedMethodsCore().add(ControllerMethodsCore.DELETE);
    }
}
