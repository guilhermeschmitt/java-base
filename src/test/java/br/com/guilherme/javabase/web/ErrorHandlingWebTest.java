package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import br.com.guilherme.javabase.test.IntegrationTest;

@ExtendWith(OutputCaptureExtension.class)
class ErrorHandlingWebTest extends IntegrationTest {

    private String admin() {
        return token(1L, 42L, "CLIENT_ADMIN");
    }

    @Test
    void unexpectedErrorAnswersAGenericMessageAndLogsTheCause(final CapturedOutput output) throws Exception {
        final var result = doGet(admin(), "/boom").andExpect(status().isInternalServerError());

        assertEquals("An unexpected error occurred", body(result).get("message").asString());
        assertFalse(result.andReturn().getResponse().getContentAsString().contains("internal detail"));
        assertTrue(output.getAll().contains("java.lang.IllegalStateException: internal detail"));
        assertTrue(output.getAll().contains("Caused by: java.lang.IllegalArgumentException: root cause"));
        assertTrue(output.getAll().contains("at br.com.guilherme.javabase.web.FailingController.boom"));
    }

    @Test
    void sortByAMissingFieldIsABadRequest() throws Exception {
        for (final String sort : new String[] { "naoexiste", "name.naoexiste" })
            doGet(admin(), "/accounts?sort=" + sort).andExpect(status().isBadRequest());
    }

    @Test
    void requestErrorsKeepTheirStatus() throws Exception {
        doGet(admin(), "/nowhere").andExpect(status().isNotFound());
        doGet(admin(), "/echo").andExpect(status().isMethodNotAllowed());
        doGet(admin(), "/teapot").andExpect(status().isIAmATeapot());
        perform(admin(), MockMvcRequestBuilders.post("/echo").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
        perform(admin(), MockMvcRequestBuilders.post("/echo").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
