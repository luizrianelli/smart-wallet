package br.com.smartwallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class TelegramIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UsuarioRepository usuarios;
    @Autowired TransacaoRepository transacoes;
    @Autowired ReceitaRepository receitas;
    @MockitoBean TelegramClient telegram;
    @MockitoBean GeminiClient gemini;

    @BeforeEach void configurar() throws Exception {
        when(telegram.ativo()).thenReturn(true);
        when(telegram.segredoConfere("segredo-certo")).thenReturn(true);
        when(telegram.usuarioDoBot()).thenReturn("SmartWalletBot");
        when(gemini.interpretarLancamento(anyString(),any(),anyList())).thenThrow(new IllegalStateException("sem IA"));
    }

    String cadastro(String email) throws Exception {
        String json=mapper.writeValueAsString(new Dtos.Cadastro("Luiz Teste",email,"SenhaForte123!"));
        String body=mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer "+mapper.readTree(body).path("accessToken").asText();
    }
    void mensagem(long chat,String texto) throws Exception {
        String update=mapper.writeValueAsString(java.util.Map.of("update_id",1,"message",java.util.Map.of(
            "message_id",1,"text",texto,"chat",java.util.Map.of("id",chat,"type","private"))));
        mvc.perform(post("/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token","segredo-certo")
            .contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isOk());
    }
    String conectar(String email,long chat) throws Exception {
        String token=cadastro(email);
        String body=mvc.perform(post("/conta/telegram/codigo").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("link").value(org.hamcrest.Matchers.startsWith("https://t.me/SmartWalletBot?start=")))
            .andReturn().getResponse().getContentAsString();
        mensagem(chat,"/start "+mapper.readTree(body).path("codigo").asText());
        return token;
    }

    @Test void webhookSemSegredoERecusado() throws Exception {
        mvc.perform(post("/telegram/webhook").contentType(MediaType.APPLICATION_JSON).content("{\"message\":{\"text\":\"gastei 30\",\"chat\":{\"id\":5,\"type\":\"private\"}}}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token","errado").contentType(MediaType.APPLICATION_JSON)
            .content("{\"message\":{\"text\":\"gastei 30\",\"chat\":{\"id\":5,\"type\":\"private\"}}}")).andExpect(status().isUnauthorized());
    }

    @Test void conectaRegistraDespesaEDesfaz() throws Exception {
        String token=conectar("telegram-despesa@example.com",7001L);
        Long id=usuarios.findByEmail("telegram-despesa@example.com").orElseThrow().getId();
        assertThat(usuarios.findById(id).orElseThrow().getTelegramChatId()).isEqualTo(7001L);
        mvc.perform(get("/conta/telegram").header("Authorization",token)).andExpect(jsonPath("conectado").value(true));
        mensagem(7001L,"gastei 30 com cinema");
        var lista=transacoes.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(id,LocalDate.now().minusDays(3),LocalDate.now().plusDays(2));
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).getValor()).isEqualByComparingTo("30.00");
        assertThat(lista.get(0).getDescricao()).isEqualTo("Cinema");
        assertThat(lista.get(0).getCategoria()).isEqualTo("Lazer");
        verify(telegram,atLeastOnce()).enviar(eq(7001L),contains("Despesa registrada"));
        mensagem(7001L,"/desfazer");
        assertThat(transacoes.findById(lista.get(0).getId())).isEmpty();
    }

    @Test void usaAIaQuandoDisponivelParaReceitas() throws Exception {
        conectar("telegram-receita@example.com",7002L);
        Long id=usuarios.findByEmail("telegram-receita@example.com").orElseThrow().getId();
        doReturn(new GeminiClient.Lancamento("RECEITA",new BigDecimal("1500"),"Salário de dezembro","Salário",LocalDate.now().toString()))
            .when(gemini).interpretarLancamento(eq("caiu meu salário de 1500"),any(),anyList());
        mensagem(7002L,"caiu meu salário de 1500");
        var lista=receitas.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(id,LocalDate.now().minusDays(3),LocalDate.now().plusDays(2));
        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).getCategoria()).isEqualTo("Salário");
    }

    @Test void chatNaoConectadoNaoRegistraNada() throws Exception {
        long antes=transacoes.count();
        mensagem(7999L,"gastei 50 no mercado");
        assertThat(transacoes.count()).isEqualTo(antes);
        verify(telegram).enviar(eq(7999L),contains("ainda não está ligado"));
        mensagem(7999L,"/start CODIGOXX");
        verify(telegram).enviar(eq(7999L),contains("inválido ou expirado"));
    }

    @Test void desconectarDesligaOChat() throws Exception {
        String token=conectar("telegram-sair@example.com",7003L);
        mvc.perform(delete("/conta/telegram").header("Authorization",token)).andExpect(status().isNoContent());
        assertThat(usuarios.findByTelegramChatId(7003L)).isEmpty();
    }

    @Test void leituraSimplesEntendeFrasesComuns() {
        var a=TelegramService.InterpretadorSimples.ler("uber 18,50");
        assertThat(a.tipo()).isEqualTo("DESPESA");assertThat(a.valor()).isEqualByComparingTo("18.50");assertThat(a.categoria()).isEqualTo("Uber");
        var b=TelegramService.InterpretadorSimples.ler("mercado 1.200,00 ontem");
        assertThat(b.valor()).isEqualByComparingTo("1200.00");assertThat(b.categoria()).isEqualTo("Mercado");
        assertThat(b.data()).isEqualTo(LocalDate.now(TelegramService.FUSO).minusDays(1).toString());
        var c=TelegramService.InterpretadorSimples.ler("recebi 1500 de salário");
        assertThat(c.tipo()).isEqualTo("RECEITA");assertThat(c.categoria()).isEqualTo("Salário");
        assertThat(TelegramService.InterpretadorSimples.ler("oi, tudo bem?").tipo()).isEqualTo("NENHUM");
    }
}
