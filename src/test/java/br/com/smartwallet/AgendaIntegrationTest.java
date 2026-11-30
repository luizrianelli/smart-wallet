package br.com.smartwallet;

import com.fasterxml.jackson.databind.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class AgendaIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AgendaService service;
    @Autowired TransacaoRepository transacoes;
    @MockitoBean GeminiClient gemini;
    String token(String suffix)throws Exception{
        String body=mapper.writeValueAsString(new Dtos.Cadastro("Agenda",suffix+"@example.com","SenhaForte123!"));
        return "Bearer "+mapper.readTree(mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("accessToken").asText();
    }
    Map<String,Object> cadastro(String tipo,String date,int n,String valor,String juros){return Map.of("tipo",tipo,"primeiroVencimento",date,"parcelas",n,"valor",valor,"juros",juros,"descricao","Compra teste","categoria","Lazer");}
    JsonNode criar(String token,Map<String,Object> body)throws Exception{return mapper.readTree(mvc.perform(post("/agenda").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());}
    JsonNode mes(String token,String mes)throws Exception{return mapper.readTree(mvc.perform(get("/agenda").header("Authorization",token).param("mes",mes)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    void acao(String token,long id,String action,String body)throws Exception{mvc.perform(post("/agenda/"+id+"/"+action).header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());}
    void saldo(String token,String mes,double saldo)throws Exception{mvc.perform(get("/resumo-financeiro").header("Authorization",token).param("mes",mes)).andExpect(status().isOk()).andExpect(jsonPath("saldoDisponivel").value(saldo));}
    @Test void parcelasComJurosPreservamCentavosEFimDoMes()throws Exception{
        String t=token("agenda-centavos");criar(t,cadastro("PARCELADA","2024-01-31",3,"100.00","0.01"));
        assertThat(mes(t,"2023-12")).isEmpty();
        JsonNode jan=mes(t,"2024-01").get(0),fev=mes(t,"2024-02").get(0),mar=mes(t,"2024-03").get(0);
        assertThat(jan.path("valor").decimalValue()).isEqualByComparingTo("33.33");assertThat(fev.path("vencimento").asText()).isEqualTo("2024-02-29");assertThat(mar.path("vencimento").asText()).isEqualTo("2024-03-31");assertThat(mar.path("valor").decimalValue()).isEqualByComparingTo("33.35");
        assertThat(jan.path("valor").decimalValue().add(fev.path("valor").decimalValue()).add(mar.path("valor").decimalValue())).isEqualByComparingTo("100.01");assertThat(mes(t,"2024-04")).isEmpty();saldo(t,"2024-03",0);
    }
    @Test void somentePagamentoDebitaNaDataRealEDesfazerRestaura()throws Exception{
        String t=token("agenda-caixa");long id=criar(t,cadastro("UNICA","2024-02-10",1,"50","0")).path("id").asLong();
        saldo(t,"2024-03",0);String p="{\"vencimento\":\"2024-02-10\",\"pagaEm\":\"2024-03-05\"}";
        acao(t,id,"pagar",p);acao(t,id,"pagar",p);saldo(t,"2024-02",0);saldo(t,"2024-03",-50);
        JsonNode conta=mes(t,"2024-02").get(0);assertThat(conta.path("paga").asBoolean()).isTrue();assertThat(conta.path("pagaEm").asText()).isEqualTo("2024-03-05");
        acao(t,id,"desfazer","{\"vencimento\":\"2024-02-10\"}");saldo(t,"2024-03",0);assertThat(mes(t,"2024-02").get(0).path("paga").asBoolean()).isFalse();
    }
    @Test void mensalidadeRecorreSemLimiteArtificialEEncerraSemApagarPagamentos()throws Exception{
        String t=token("agenda-mensal");long id=criar(t,cadastro("MENSAL","2024-01-31",1,"39.90","0")).path("id").asLong();
        assertThat(mes(t,"2025-02").get(0).path("vencimento").asText()).isEqualTo("2025-02-28");assertThat(mes(t,"2030-01")).hasSize(1);
        acao(t,id,"pagar","{\"vencimento\":\"2024-01-31\",\"pagaEm\":\"2024-01-31\"}");
        acao(t,id,"encerrar","{\"vencimento\":\"2024-02-29\"}");assertThat(mes(t,"2024-01").get(0).path("paga").asBoolean()).isTrue();assertThat(mes(t,"2024-02")).isEmpty();saldo(t,"2024-03",-39.9);
        mvc.perform(post("/agenda/"+id+"/pagar").header("Authorization",t).contentType(MediaType.APPLICATION_JSON).content("{\"vencimento\":\"2024-02-29\",\"pagaEm\":\"2024-02-29\"}")).andExpect(status().isBadRequest());
    }
    @Test void validaDatasValoresParcelasEAutorizacao()throws Exception{
        String a=token("agenda-auth-a"),b=token("agenda-auth-b");long id=criar(a,cadastro("PARCELADA","2024-01-15",3,"90","10")).path("id").asLong();
        assertThat(mes(b,"2024-01")).isEmpty();mvc.perform(get("/agenda").param("mes","2024-01")).andExpect(status().isUnauthorized());
        mvc.perform(post("/agenda/"+id+"/pagar").header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content("{\"vencimento\":\"2024-01-15\",\"pagaEm\":\"2024-01-15\"}")).andExpect(status().isNotFound());
        for(String action:List.of("encerrar","desfazer"))mvc.perform(post("/agenda/"+id+"/"+action).header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content("{\"vencimento\":\"2024-01-15\"}")).andExpect(status().isNotFound());
        for(var body:List.of(cadastro("PARCELADA","2024-01-01",0,"100","0"),cadastro("PARCELADA","2024-01-01",601,"100","0"),cadastro("PARCELADA","2024-01-01",3,"0.01","0"),cadastro("MENSAL","2024-01-01",2,"100","0"),cadastro("UNICA","2024-01-01",1,"100","1"),cadastro("PARCELADA","2024-01-01",3,"100","-1"),cadastro("UNICA","1000-01-01",1,"100","0")))
            mvc.perform(post("/agenda").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        for(String body:List.of("{\"vencimento\":\"2024-01-16\",\"pagaEm\":\"2024-01-15\"}","{\"vencimento\":\"2024-01-15\",\"pagaEm\":\""+AgendaService.hoje().plusDays(1)+"\"}"))
            mvc.perform(post("/agenda/"+id+"/pagar").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        saldo(a,"2024-03",0);
    }
    @Test void pagamentosConcorrentesNaoDuplicamDebito()throws Exception{
        String t=token("agenda-concorrencia");JsonNode a=criar(t,cadastro("UNICA","2024-01-10",1,"75","0"));long id=a.path("id").asLong(),user=a.path("usuarioId").asLong();
        ExecutorService pool=Executors.newFixedThreadPool(4);
        try{List<Callable<Void>> jobs=new ArrayList<>();for(int i=0;i<4;i++)jobs.add(()->{service.pagar(user,id,LocalDate.of(2024,1,10),LocalDate.of(2024,1,10));return null;});for(Future<Void> f:pool.invokeAll(jobs))f.get(10,TimeUnit.SECONDS);}finally{pool.shutdownNow();}
        saldo(t,"2024-01",-75);assertThat(transacoes.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(user,LocalDate.of(2024,1,1),LocalDate.of(2024,2,1))).hasSize(1);
    }
    @Test void excluirLancamentoPagoPermiteMarcarNovamenteSemReferenciaOrfa()throws Exception{
        String t=token("agenda-exclusao");long id=criar(t,cadastro("UNICA","2024-01-10",1,"25","0")).path("id").asLong();String body="{\"vencimento\":\"2024-01-10\",\"pagaEm\":\"2024-01-10\"}";
        acao(t,id,"pagar",body);long transacao=mes(t,"2024-01").get(0).path("transacaoId").asLong();
        mvc.perform(delete("/transacoes/"+transacao).header("Authorization",t)).andExpect(status().isNoContent());assertThat(mes(t,"2024-01").get(0).path("paga").asBoolean()).isFalse();saldo(t,"2024-01",0);acao(t,id,"pagar",body);saldo(t,"2024-01",-25);
    }
    @Test void receitaMensalSoCreditaAposConfirmarEDesfazerRemoveCredito()throws Exception{
        String t=token("agenda-receita");String body="{\"descricao\":\"Salário\",\"categoria\":\"Salário\",\"valor\":2500,\"primeiroVencimento\":\"2024-01-31\"}";
        long id=mapper.readTree(mvc.perform(post("/agenda/receitas").header("Authorization",t).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asLong();
        JsonNode fev=mes(t,"2024-02").get(0);assertThat(fev.path("natureza").asText()).isEqualTo("RECEITA");assertThat(fev.path("vencimento").asText()).isEqualTo("2024-02-29");saldo(t,"2024-03",0);
        String pagamento="{\"vencimento\":\"2024-02-29\",\"pagaEm\":\"2024-03-01\"}";acao(t,id,"pagar",pagamento);acao(t,id,"pagar",pagamento);saldo(t,"2024-02",0);saldo(t,"2024-03",2500);
        JsonNode recebida=mes(t,"2024-02").get(0);assertThat(recebida.path("paga").asBoolean()).isTrue();assertThat(recebida.path("receitaId").asLong()).isPositive();assertThat(recebida.path("transacaoId").isNull()).isTrue();
        acao(t,id,"desfazer","{\"vencimento\":\"2024-02-29\"}");saldo(t,"2024-03",0);assertThat(mes(t,"2024-02").get(0).path("paga").asBoolean()).isFalse();
        acao(t,id,"encerrar","{\"vencimento\":\"2024-03-31\"}");assertThat(mes(t,"2024-03")).isEmpty();assertThat(mes(t,"2024-02")).hasSize(1);
    }
    @Test void receitaMensalIsoladaEntreUsuariosEExcluirRecebimentoNaoDeixaVinculoOrfao()throws Exception{
        String a=token("agenda-receita-a"),b=token("agenda-receita-b");
        long id=mapper.readTree(mvc.perform(post("/agenda/receitas").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content("{\"descricao\":\"Salário\",\"categoria\":\"Salário\",\"valor\":100,\"primeiroVencimento\":\"2024-01-01\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asLong();
        assertThat(mes(b,"2024-01")).isEmpty();String p="{\"vencimento\":\"2024-01-01\",\"pagaEm\":\"2024-01-01\"}";
        mvc.perform(post("/agenda/"+id+"/pagar").header("Authorization",b).contentType(MediaType.APPLICATION_JSON).content(p)).andExpect(status().isNotFound());acao(a,id,"pagar",p);
        long receita=mes(a,"2024-01").get(0).path("receitaId").asLong();mvc.perform(delete("/receitas/"+receita).header("Authorization",a)).andExpect(status().isNoContent());saldo(a,"2024-01",0);assertThat(mes(a,"2024-01").get(0).path("paga").asBoolean()).isFalse();acao(a,id,"pagar",p);saldo(a,"2024-01",100);
    }
}
