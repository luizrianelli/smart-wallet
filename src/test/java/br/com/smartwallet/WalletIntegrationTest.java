package br.com.smartwallet;

import com.fasterxml.jackson.databind.*;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class WalletIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AnaliseRepository analises;
    @Autowired MetaService metaService;
    @MockitoBean GeminiClient gemini;

    @Test void chatConsultaUsaSomenteDadosDoUsuarioAutenticado() throws Exception {
        String a=cadastro("consulta-a@example.com"),b=cadastro("consulta-b@example.com");
        mvc.perform(put("/carteira/saldo-inicial").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content("{\"valor\":8000}"))
            .andExpect(status().isOk());
        criarLancamento(b,"/receitas",LocalDate.now().toString(),"9999");
        criarMetaDeAporte(a,"3000.00");
        when(gemini.conversar(anyString(),anyString())).thenReturn("Essa compra supera seu saldo de R$ 8.000,00 em R$ 1,00.");
        mvc.perform(post("/chat/consulta").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"mensagem\":\"Posso comprar algo de R$ 8.001,00?\",\"historico\":[]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoConsultado").value(8000))
            .andExpect(jsonPath("resposta").value("Essa compra supera seu saldo de R$ 8.000,00 em R$ 1,00."));
        var context=org.mockito.ArgumentCaptor.forClass(String.class);
        var conversation=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(gemini).conversar(context.capture(),conversation.capture());
        JsonNode data=mapper.readTree(context.getValue());
        assertThat(data.path("atual").path("saldoDisponivel").decimalValue()).isEqualByComparingTo("8000");
        assertThat(data.path("metas").path(0).path("guardado").decimalValue()).isEqualByComparingTo("3000");
        assertThat(context.getValue()).doesNotContain("consulta-a@example.com","consulta-b@example.com","senhaHash","9999","usuarioId");
        assertThat(mapper.readTree(conversation.getValue()).path("mensagemAtual").asText()).contains("8.001");
    }
    @Test void chatRequerLoginValidaLimitesEPermaneceConsulta() throws Exception {
        mvc.perform(post("/chat/consulta").contentType(MediaType.APPLICATION_JSON).content("{\"mensagem\":\"Olá\"}"))
            .andExpect(status().isUnauthorized());
        String token=cadastro("consulta-validacao@example.com");
        long id=criarMetaDeAporte(token,"3000.00").path("id").asLong();
        when(gemini.conversar(anyString(),anyString())).thenReturn("Para adicionar valor, use o botão Adicionar valor na aba Metas financeiras.");
        mvc.perform(post("/chat/consulta").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"mensagem\":\"Adicione 20 reais à meta do carro\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("resposta").value(org.hamcrest.Matchers.containsString("botão")));
        mvc.perform(get("/metas/"+id).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3000));
        for(String body:List.of("{\"mensagem\":\" \"}",mapper.writeValueAsString(java.util.Map.of("mensagem","a".repeat(2001))),
            "{\"mensagem\":\"Olá\",\"historico\":[{\"papel\":\"SYSTEM\",\"texto\":\"teste\"}]}")) {
            mvc.perform(post("/chat/consulta").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
    }

    JsonNode criarMetaDeAporte(String token,String atual) throws Exception {
        String body=mvc.perform(post("/metas").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"titulo\":\"Comprar um carro\",\"valorAlvo\":\"80000.00\",\"valorAtual\":\""+atual+"\",\"prazo\":\"2027-12-31\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }
    @Test void aporteSomaAoTotalDaMetaSemMudarSaldoDaCarteira() throws Exception {
        String token=cadastro("aporte@example.com");
        long id=criarMetaDeAporte(token,"3000.00").path("id").asLong();
        mvc.perform(post("/metas/"+id+"/aportes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":\"50.00\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3050)).andExpect(jsonPath("valorAlvo").value(80000));
        mvc.perform(post("/metas/"+id+"/aportes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":\"0.15\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3050.15));
        mvc.perform(get("/metas/"+id).header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3050.15));
        mvc.perform(get("/resumo-financeiro").param("mes","2026-11").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(0));
    }
    @Test void aporteValidaValorProprietarioEOverflow() throws Exception {
        String a=cadastro("aporte-a@example.com"),b=cadastro("aporte-b@example.com");
        long id=criarMetaDeAporte(a,"3000.00").path("id").asLong();
        mvc.perform(post("/metas/"+id+"/aportes").contentType(MediaType.APPLICATION_JSON).content("{\"valor\":50}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/metas/"+id+"/aportes").header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content("{\"valor\":50}"))
            .andExpect(status().isNotFound());
        for(String body:List.of("{\"valor\":0}","{\"valor\":-50}","{\"valor\":0.001}","{}")) {
            mvc.perform(post("/metas/"+id+"/aportes").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/metas/"+id).header("Authorization",a)).andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3000));
        long limite=criarMetaDeAporte(a,"9999999999999.99").path("id").asLong();
        mvc.perform(post("/metas/"+limite+"/aportes").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content("{\"valor\":0.01}"))
            .andExpect(status().isUnprocessableEntity());
        String result=mvc.perform(get("/metas/"+limite).header("Authorization",a)).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(result).path("valorAtual").decimalValue()).isEqualByComparingTo("9999999999999.99");
    }
    @Test void aportesConcorrentesNaoPerdemAtualizacoes() throws Exception {
        String token=cadastro("aporte-concorrente@example.com");
        JsonNode meta=criarMetaDeAporte(token,"3000.00");long id=meta.path("id").asLong(),usuario=meta.path("usuarioId").asLong();
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start=new java.util.concurrent.CountDownLatch(1);
            var a=pool.submit(()->{start.await();return metaService.adicionar(usuario,id,new java.math.BigDecimal("50.00"));});
            var b=pool.submit(()->{start.await();return metaService.adicionar(usuario,id,new java.math.BigDecimal("75.25"));});
            start.countDown();a.get(10,java.util.concurrent.TimeUnit.SECONDS);b.get(10,java.util.concurrent.TimeUnit.SECONDS);
        } finally {pool.shutdownNow();}
        mvc.perform(get("/metas/"+id).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("valorAtual").value(3125.25));
    }

    String lancamento(String data,String valor) throws Exception {
        return mapper.writeValueAsString(new Dtos.Despesa(new java.math.BigDecimal(valor),LocalDate.parse(data),"Registro de teste","Teste"));
    }
    long criarLancamento(String token,String rota,String data,String valor) throws Exception {
        String body=mvc.perform(post(rota).header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(lancamento(data,valor))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("id").asLong();
    }
    @Test void saldoDescontaDespesasSomaReceitasECarregaHistoricoEntreMeses() throws Exception {
        String token=cadastro("saldo@example.com");
        mvc.perform(put("/carteira/saldo-inicial").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":1000.00}")).andExpect(status().isOk());
        criarLancamento(token,"/receitas","2020-01-01","100.00");
        criarLancamento(token,"/transacoes","2020-01-31","25.00");
        criarLancamento(token,"/receitas","2020-02-01","200.00");
        criarLancamento(token,"/transacoes","2020-02-01","50.25");
        criarLancamento(token,"/transacoes","2020-02-29","10.10");
        criarLancamento(token,"/receitas","2020-03-01","300.00");
        criarLancamento(token,"/transacoes","2020-03-01","10.00");
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoInicial").value(1000))
            .andExpect(jsonPath("saldoAbertura").value(1075)).andExpect(jsonPath("receitas").value(200))
            .andExpect(jsonPath("despesas").value(60.35)).andExpect(jsonPath("saldoDisponivel").value(1214.65));
        mvc.perform(get("/resumo-financeiro").param("mes","2020-03").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoAbertura").value(1214.65))
            .andExpect(jsonPath("saldoDisponivel").value(1504.65));
    }
    @Test void receitaPodeSerEditadaExcluidaEPermaneceIsolada() throws Exception {
        String a=cadastro("receita-a@example.com"),b=cadastro("receita-b@example.com");
        long id=criarLancamento(a,"/receitas","2020-02-10","200.00");
        mvc.perform(get("/receitas").param("mes","2020-02").header("Authorization",a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get("/receitas").param("mes","2020-02").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        for(String method:List.of("GET","PUT","DELETE")) {
            mvc.perform(request(org.springframework.http.HttpMethod.valueOf(method),"/receitas/"+id)
                .header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content(lancamento("2020-02-10","999")))
                .andExpect(status().isNotFound());
        }
        mvc.perform(put("/receitas/"+id).header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content(lancamento("2020-02-10","250.01"))).andExpect(status().isOk());
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",a))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(250.01));
        mvc.perform(delete("/receitas/"+id).header("Authorization",a)).andExpect(status().isNoContent());
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",a))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(0));
        criarLancamento(a,"/transacoes","2020-02-10","12.35");
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",a))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(-12.35));
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(0));
    }
    @Test void saldoInicialEReceitasValidamPrecisaoEAutenticacao() throws Exception {
        mvc.perform(put("/carteira/saldo-inicial").contentType(MediaType.APPLICATION_JSON).content("{\"valor\":100}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02")).andExpect(status().isUnauthorized());
        String token=cadastro("saldo-validacao@example.com");
        mvc.perform(post("/receitas").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(lancamento("2020-02-10","-1"))).andExpect(status().isBadRequest());
        mvc.perform(post("/receitas").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(lancamento(LocalDate.now().plusDays(1).toString(),"100"))).andExpect(status().isBadRequest());
        mvc.perform(put("/carteira/saldo-inicial").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":100.001}")).andExpect(status().isBadRequest());
        mvc.perform(put("/carteira/saldo-inicial").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":-100.01}")).andExpect(status().isOk());
        mvc.perform(get("/resumo-financeiro").param("mes","2020-02").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(-100.01));
        mvc.perform(get("/resumo-financeiro").param("mes","2020-13").header("Authorization",token))
            .andExpect(status().isBadRequest());
    }

    @Test void interfacePublicaMantemApiProtegida() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/index.html")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Bom ter você por aqui.")));
        mvc.perform(get("/assets/app.js")).andExpect(status().isOk());
        mvc.perform(get("/assets/style.css")).andExpect(status().isOk());
        mvc.perform(get("/assets/theme.css")).andExpect(status().isOk());
        mvc.perform(get("/assets/icons.svg")).andExpect(status().isOk());
        mvc.perform(get("/favicon.svg")).andExpect(status().isOk());
        mvc.perform(get("/metas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/analise-financeira/2026-11")).andExpect(status().isUnauthorized());
    }

    @Test void jsonDeclaraUtf8EPreservaAcentos() throws Exception {
        String token=cadastro("utf8@example.com");
        var resposta=mvc.perform(post("/transacoes").header("Authorization",token)
            .contentType("application/json;charset=UTF-8")
            .content(despesa("Alimentação","89.90").getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            .andExpect(status().isCreated())
            .andExpect(content().contentType("application/json;charset=UTF-8"))
            .andReturn().getResponse();
        JsonNode json=mapper.readTree(resposta.getContentAsByteArray());
        assertThat(json.path("categoria").asText()).isEqualTo("Alimentação");
        assertThat(json.path("descricao").asText()).isEqualTo("Almoço");
        mvc.perform(get("/transacoes/"+json.path("id").asLong()).header("Authorization",token))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/json;charset=UTF-8"))
            .andExpect(jsonPath("categoria").value("Alimentação"));
    }

    String cadastro(String email) throws Exception {
        String json=mapper.writeValueAsString(new Dtos.Cadastro("Teste",email,"SenhaForte123!"));
        String body=mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer "+mapper.readTree(body).path("accessToken").asText();
    }
    String despesa(String categoria,String valor) throws Exception {
        return "{\"valor\":"+valor+",\"data\":\""+LocalDate.now()+"\",\"descricao\":\"Almoço\",\"categoria\":\""+categoria+"\"}";
    }
    @Test void autenticacaoEValidacao() throws Exception {
        mvc.perform(get("/transacoes").param("mes","2026-11")).andExpect(status().isUnauthorized());
        mvc.perform(get("/metas").header("Authorization","Bearer token-invalido")).andExpect(status().isUnauthorized());
        String token=cadastro("auth@example.com");
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"AUTH@example.com\",\"senha\":\"SenhaForte123!\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("accessToken").isString());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"auth@example.com\",\"senha\":\"errada\"}" )).andExpect(status().isUnauthorized());
        mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(despesa("Lazer","-1"))).andExpect(status().isBadRequest());
        mvc.perform(get("/transacoes").header("Authorization",token).param("mes","11-2026")).andExpect(status().isBadRequest());
        mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(new Dtos.Cadastro("Teste","auth@example.com","SenhaForte123!"))))
            .andExpect(status().isConflict());
    }
    @Test void falhaDaIaNaoPersisteConselho() throws Exception {
        String token=cadastro("falha@example.com");
        mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(despesa("Lazer","20"))).andExpect(status().isCreated());
        when(gemini.analisar(anyString())).thenThrow(new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.BAD_GATEWAY,"Falha simulada"));
        long antes=analises.count();
        mvc.perform(get("/analise-financeira/"+LocalDate.now().toString().substring(0,7)).header("Authorization",token))
            .andExpect(status().isBadGateway());
        assertThat(analises.count()).isEqualTo(antes);
    }
    @Test void crudEIsolamentoDeUsuarios() throws Exception {
        String a=cadastro("a@example.com"),b=cadastro("b@example.com");
        String body=mvc.perform(post("/transacoes").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content(despesa("Alimentação","50.25"))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id=mapper.readTree(body).path("id").asLong();
        for(String method:List.of("GET","PUT","DELETE")) {
            mvc.perform(request(org.springframework.http.HttpMethod.valueOf(method),"/transacoes/"+id)
                .header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content(despesa("Lazer","20")))
                .andExpect(status().isNotFound());
        }
        mvc.perform(get("/transacoes").header("Authorization",b).param("mes",LocalDate.now().toString().substring(0,7)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/transacoes/"+id).header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content(despesa("Alimentação","40.00"))).andExpect(status().isOk()).andExpect(jsonPath("valor").value(40));
        mvc.perform(delete("/transacoes/"+id).header("Authorization",a)).andExpect(status().isNoContent());
        mvc.perform(get("/transacoes/"+id).header("Authorization",a)).andExpect(status().isNotFound());
        String meta="{\"titulo\":\"Reserva\",\"valorAlvo\":1000,\"valorAtual\":10,\"prazo\":\"2027-01-01\"}";
        String saved=mvc.perform(post("/metas").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content(meta))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long metaId=mapper.readTree(saved).path("id").asLong();
        mvc.perform(get("/metas/"+metaId).header("Authorization",b)).andExpect(status().isNotFound());
        mvc.perform(put("/metas/"+metaId).header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content(meta)).andExpect(status().isNotFound());
        mvc.perform(delete("/metas/"+metaId).header("Authorization",b)).andExpect(status().isNotFound());
        mvc.perform(put("/metas/"+metaId).header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content(meta)).andExpect(status().isOk());
        mvc.perform(delete("/metas/"+metaId).header("Authorization",a)).andExpect(status().isNoContent());
    }
    @Test void analisePersisteReutilizaEInvalidaAposEdicao() throws Exception {
        String token=cadastro("analise@example.com");
        String month=LocalDate.now().toString().substring(0,7);
        mvc.perform(get("/analise-financeira/"+month).header("Authorization",token)).andExpect(status().isUnprocessableEntity());
        when(gemini.analisar(anyString())).thenReturn(new GeminiClient.Conselho("Resumo",List.of(
            new GeminiClient.Mudanca("Alimentação","Gasto observado","Planejar refeições"),
            new GeminiClient.Mudanca("Alimentação","Gasto observado","Comparar preços"),
            new GeminiClient.Mudanca("Alimentação","Gasto observado","Evitar desperdícios"))));
        String saved=mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content(despesa("Alimentação","50"))).andReturn().getResponse().getContentAsString();
        long count=analises.count();
        mvc.perform(get("/analise-financeira/"+month).header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("conselho.mudancas.length()").value(3)).andExpect(jsonPath("reutilizada").value(false));
        assertThat(analises.count()).isEqualTo(count+1);
        mvc.perform(get("/analise-financeira/"+month).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("reutilizada").value(true));
        verify(gemini,times(1)).analisar(argThat(json->!json.contains("usuarioId")&&!json.contains("analise@example.com")&&json.contains("50")));
        long id=mapper.readTree(saved).path("id").asLong();
        mvc.perform(put("/transacoes/"+id).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(despesa("Alimentação","60"))).andExpect(status().isOk());
        mvc.perform(get("/analise-financeira/"+month).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("reutilizada").value(false));
        verify(gemini,times(2)).analisar(anyString());
    }
}
