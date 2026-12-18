package br.com.smartwallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class CambioIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoSpyBean CambioService cambio;
    @MockitoBean GeminiClient gemini;

    String cadastro(String email) throws Exception {
        String json=mapper.writeValueAsString(new Dtos.Cadastro("Teste",email,"SenhaForte123!"));
        String body=mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer "+mapper.readTree(body).path("accessToken").asText();
    }

    @Test void despesaEmDolarEConvertidaParaAMoedaDaConta() throws Exception {
        String token=cadastro("cambio@example.com");
        doReturn(new BigDecimal("5.5")).when(cambio).cotacao(eq("USD"),eq("BRL"),any());
        mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":100,\"data\":\""+LocalDate.now()+"\",\"descricao\":\"Hotel\",\"categoria\":\"Lazer\",\"moeda\":\"USD\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("valor").value(550.00))
            .andExpect(jsonPath("moedaOriginal").value("USD")).andExpect(jsonPath("valorOriginal").value(100));
        mvc.perform(post("/receitas").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":10,\"data\":\""+LocalDate.now()+"\",\"descricao\":\"Freela\",\"categoria\":\"Bônus\",\"moeda\":\"BRL\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("valor").value(10)).andExpect(jsonPath("moedaOriginal").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":1,\"data\":\""+LocalDate.now()+"\",\"descricao\":\"X\",\"categoria\":\"Lazer\",\"moeda\":\"XYZ\"}"))
            .andExpect(status().isBadRequest());
    }
}
