package br.com.guilherme.javabase.web;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.service.BaseServiceImpl;

@Service
public class AccountService extends BaseServiceImpl<Account, Long> {

    public AccountService(final AccountRepository repository) {
        super(repository);
    }
}
