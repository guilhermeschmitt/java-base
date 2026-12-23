package br.com.guilherme.javabase.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ApiPermissionsTest {

    private static final Set<String> PERMISSIONS = Set.of("READ_USER", "CREATE_USER", "READ_CALENDAR_EVENT",
            "READ_DEPARTMENT_OPTIONS", "READ_CALENDAR_EVENT_OPTIONS");

    @Test
    void groupsByResource() {
        assertEquals(Map.of("USER", "CR", "CALENDAR_EVENT", "RO", "DEPARTMENT", "O"),
                ApiPermissions.group(PERMISSIONS));
    }

    @Test
    void expandUndoesGroup() {
        assertEquals(PERMISSIONS, ApiPermissions.expand(ApiPermissions.group(PERMISSIONS)));
    }

    @Test
    void rejectsAPermissionOutOfFormat() {
        assertThrows(IllegalArgumentException.class, () -> ApiPermissions.group(Set.of("USER")));
        assertThrows(IllegalArgumentException.class, () -> ApiPermissions.group(Set.of("APPROVE_USER")));
    }

    @Test
    void ignoresAMissingOrUnexpectedClaim() {
        assertEquals(Set.of(), ApiPermissions.expand(null));
        assertEquals(Set.of(), ApiPermissions.expand("READ_USER"));
        assertEquals(Set.of(), ApiPermissions.expand(Map.of("USER", List.of("READ"))));
    }
}
