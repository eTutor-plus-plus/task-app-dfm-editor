package at.jku.dke.dfm.editor.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "dfm.editor.max-request-bytes=100")
@AutoConfigureMockMvc
class SecurityFiltersTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void rejectsOversizedBody() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN).content("x".repeat(101)))
            .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void addsSecurityHeaders() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN).content("x".repeat(101)))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(header().exists("Content-Security-Policy"));
    }

    @Test
    void rejectsMultipleRecursiveConnectionWithPosition() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .content("dimension D {\n  a =[role]= a;\n};"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.length()").value(1))
            .andExpect(jsonPath("$.errors[0].line").value(2))
            .andExpect(jsonPath("$.errors[0].column").value(14));
    }

    @Test
    void explainsHowToWriteARecursiveConnection() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .content("dimension D {\n  a - a;\n};"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].message")
                .value(org.hamcrest.Matchers.containsString("write 'a -> a'")))
            .andExpect(jsonPath("$.errors[0].line").value(2))
            .andExpect(jsonPath("$.errors[0].column").value(7));
    }

    @Test
    void returnsAllErrorsWithPositionsAndWithoutPositionInTheMessage() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .content("fact F { a b; c; d e; };\ndimension D { x y; };"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.length()").value(3))
            .andExpect(jsonPath("$.errors[0].line").value(1))
            .andExpect(jsonPath("$.errors[0].column").value(12))
            .andExpect(jsonPath("$.errors[1].column").value(20))
            .andExpect(jsonPath("$.errors[2].line").value(2))
            .andExpect(jsonPath("$.errors[2].column").value(17))
            .andExpect(jsonPath("$.errors[0].message")
                .value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("(line"))));
    }

    @Test
    void returnsEnglishErrorsWithoutLanguageHeader() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN).content("fact F { a b; };"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].message").value("Expected ';' after fact field. At token b."))
            .andExpect(jsonPath("$.errors[0].line").value(1))
            .andExpect(jsonPath("$.errors[0].column").value(12));
    }

    @ParameterizedTest
    @ValueSource(strings = {"de", "de-AT", "de-DE,de;q=0.9,en;q=0.8", "fr;q=0.9, de;q=0.8"})
    void returnsGermanErrorsForGermanLanguageHeader(String header) throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .header("Accept-Language", header).content("fact F { a b; c; d e; };"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.length()").value(2))
            .andExpect(jsonPath("$.errors[0].message")
                .value("Nach dem Faktfeld wurde ';' erwartet. Beim Token b."))
            .andExpect(jsonPath("$.errors[0].line").value(1))
            .andExpect(jsonPath("$.errors[0].column").value(12));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "en-US,de;q=0.5", "fr", "*", "", "invalid;;q=x", "de;q=0"})
    void returnsEnglishErrorsForOtherOrInvalidLanguageHeaders(String header) throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .header("Accept-Language", header).content("fact F { a b; };"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].message").value("Expected ';' after fact field. At token b."));
    }

    @Test
    void translatesTheMessageOfAnEmptyInputAndOfAnOversizedBody() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .header("Accept-Language", "de").content("  "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].message").value("Die DFM-Eingabe darf nicht leer sein."));
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN)
                .header("Accept-Language", "de").content("x".repeat(101)))
            .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void returnsASingleErrorWithoutPositionForEmptyInput() throws Exception {
        mockMvc.perform(post("/api/dfm/parse").contentType(MediaType.TEXT_PLAIN).content("  "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.length()").value(1))
            .andExpect(jsonPath("$.errors[0].line").doesNotExist())
            .andExpect(jsonPath("$.errors[0].column").doesNotExist());
    }
}
