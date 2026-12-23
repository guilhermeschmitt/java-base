package br.com.guilherme.javabase.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class DepartmentScopeTest {

    @AfterEach
    void clear() {
        CurrentUserHolder.clear();
    }

    @Test
    void managerManagesOnlyTheListedDepartments() {
        login("CLIENT_USER", List.of(1L));

        assertTrue(DepartmentScope.isManager());
        assertTrue(DepartmentScope.manages(1L));
        assertFalse(DepartmentScope.manages(2L));
        assertFalse(DepartmentScope.manages(null));
    }

    @Test
    void clientAdminManagesEveryDepartment() {
        login(DepartmentScope.ALL_DEPARTMENTS_ROLE, List.of());

        assertTrue(DepartmentScope.manages(2L));
        assertTrue(DepartmentScope.manages(null));
    }

    private static void login(final String role, final List<Long> managed) {
        CurrentUserHolder.set(new CurrentUserHolder.Context(1L, 1L, role, "jti", Instant.now(), null, managed));
    }
}
