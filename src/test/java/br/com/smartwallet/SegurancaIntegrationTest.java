package br.com.smartwallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;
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
class SegurancaIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UsuarioRepository usuarios;
    @Autowired TransacaoRepository transacoes;
    @MockitoBean GeminiClient gemini;

    static final String SENHA="SenhaForte123!";

    String cadastro(String email) throws Exception {
        String json=mapper.writeValueAsString(new Dtos.Cadastro("Teste",email,SENHA));
        String body=mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer "+mapper.readTree(body).path("accessToken").asText();
    }
    String login(String email,String senha) {
        return "{\"email\":\""+email+"\",\"senha\":\""+senha+"\"}";
    }
    long criarDespesa(String token) throws Exception {
        String body=mvc.perform(post("/transacoes").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"valor\":10,\"data\":\""+LocalDate.now()+"\",\"descricao\":\"Café\",\"categoria\":\"Lazer\"}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("id").asLong();
    }

    @Test void bloqueiaContaDepoisDeVariasSenhasErradas() throws Exception {
        cadastro("forca-bruta@example.com");
        for(int i=0;i<5;i++)
            mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("forca-bruta@example.com","Errada"+i)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("forca-bruta@example.com",SENHA)))
            .andExpect(status().isTooManyRequests());
    }

    @Test void loginDeEmailInexistenteTemMesmaRespostaQueSenhaErrada() throws Exception {
        cadastro("existe@example.com");
        String a=mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("nao-existe@example.com","QualquerSenha1")))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String b=mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("existe@example.com","QualquerSenha1")))
            .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(a).path("detail").asText()).isEqualTo(mapper.readTree(b).path("detail").asText());
    }

    @Test void trocarSenhaEncerraSessoesAntigas() throws Exception {
        String antigo=cadastro("troca@example.com");
        mvc.perform(put("/conta/senha").header("Authorization",antigo).contentType(MediaType.APPLICATION_JSON)
            .content("{\"senhaAtual\":\"SenhaErrada123\",\"novaSenha\":\"OutraSenhaForte456!\"}"))
            .andExpect(status().isForbidden());
        String body=mvc.perform(put("/conta/senha").header("Authorization",antigo).contentType(MediaType.APPLICATION_JSON)
            .content("{\"senhaAtual\":\""+SENHA+"\",\"novaSenha\":\"OutraSenhaForte456!\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String novo="Bearer "+mapper.readTree(body).path("accessToken").asText();
        mvc.perform(get("/metas").header("Authorization",antigo)).andExpect(status().isUnauthorized());
        mvc.perform(get("/metas").header("Authorization",novo)).andExpect(status().isOk());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("troca@example.com",SENHA)))
            .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login("troca@example.com","OutraSenhaForte456!")))
            .andExpect(status().isOk());
    }

    @Test void sairDeTodosInvalidaOToken() throws Exception {
        String token=cadastro("sair-todos@example.com");
        mvc.perform(get("/conta").header("Authorization",token)).andExpect(status().isOk())
            .andExpect(jsonPath("email").value("sair-todos@example.com")).andExpect(jsonPath("senhaHash").doesNotExist());
        mvc.perform(post("/conta/sair-de-todos").header("Authorization",token)).andExpect(status().isNoContent());
        mvc.perform(get("/conta").header("Authorization",token)).andExpect(status().isUnauthorized());
    }

    @Test void excluirContaApagaTodosOsDadosEExigeSenha() throws Exception {
        String token=cadastro("excluir@example.com"),outro=cadastro("permanece@example.com");
        long minha=criarDespesa(token),alheia=criarDespesa(outro);
        mvc.perform(post("/conta/excluir").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"senha\":\"SenhaErrada123\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/conta/excluir").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"senha\":\""+SENHA+"\"}")).andExpect(status().isNoContent());
        assertThat(usuarios.findByEmail("excluir@example.com")).isEmpty();
        assertThat(transacoes.findById(minha)).isEmpty();
        assertThat(transacoes.findById(alheia)).isPresent();
        mvc.perform(get("/metas").header("Authorization",token)).andExpect(status().isUnauthorized());
    }

    @Test void usuarioNaoAlcancaDadosDeOutro() throws Exception {
        String a=cadastro("dono@example.com"),b=cadastro("intruso@example.com");
        long id=criarDespesa(a);
        mvc.perform(get("/transacoes/"+id).header("Authorization",b)).andExpect(status().isNotFound());
        mvc.perform(delete("/transacoes/"+id).header("Authorization",b)).andExpect(status().isNotFound());
        assertThat(transacoes.findById(id)).isPresent();
    }

    @Test void tokenForjadoOuSemVersaoERecusado() throws Exception {
        mvc.perform(get("/metas").header("Authorization","Bearer eyJhbGciOiJub25lIn0.eyJzdWIiOiIxIn0.")).andExpect(status().isUnauthorized());
        mvc.perform(get("/conta")).andExpect(status().isUnauthorized());
    }

    @Test void cabecalhosDeSegurancaEstaoPresentes() throws Exception {
        mvc.perform(get("/"))
            .andExpect(header().string("Content-Security-Policy",org.hamcrest.Matchers.containsString("default-src 'self'")))
            .andExpect(header().string("Content-Security-Policy",org.hamcrest.Matchers.containsString("frame-ancestors 'none'")))
            .andExpect(header().string("X-Content-Type-Options","nosniff"))
            .andExpect(header().string("X-Frame-Options","DENY"))
            .andExpect(header().string("Referrer-Policy","no-referrer"));
    }

    @Test void requisicaoGrandeDemaisERecusada() throws Exception {
        String token=cadastro("grande@example.com");
        mvc.perform(post("/chat/consulta").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"mensagem\":\""+"a".repeat(300_000)+"\"}")).andExpect(status().isPayloadTooLarge());
    }

    @Test void senhaPrecisaSerForte() throws Exception {
        for(String fraca:new String[]{"Ab1!xyz","abcdef1!","ABCDEF1!","Abcdefg!","Abcdefg1"}) {
            String json=mapper.writeValueAsString(new Dtos.Cadastro("Teste","fraca-"+fraca.length()+"@example.com",fraca));
            mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("detail").value(RegraSenha.MENSAGEM));
        }
        String json=mapper.writeValueAsString(new Dtos.Cadastro("Teste","forte-8@example.com","Ab1!cdef"));
        mvc.perform(post("/auth/cadastro").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isCreated());
        String token=cadastro("troca-fraca@example.com");
        mvc.perform(put("/conta/senha").header("Authorization",token).contentType(MediaType.APPLICATION_JSON)
            .content("{\"senhaAtual\":\""+SENHA+"\",\"novaSenha\":\"semsimbolo123\"}"))
            .andExpect(status().isBadRequest());
        assertThat(RegraSenha.forte("Ção1!abc")).isTrue();
    }

    @Test void moedaDaContaPodeSerRealEuroOuDolar() throws Exception {
        String token=cadastro("moeda@example.com");
        mvc.perform(get("/conta").header("Authorization",token)).andExpect(jsonPath("moeda").value("BRL"));
        mvc.perform(put("/conta/moeda").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content("{\"moeda\":\"EUR\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("moeda").value("EUR"));
        mvc.perform(get("/conta").header("Authorization",token)).andExpect(jsonPath("moeda").value("EUR"));
        mvc.perform(put("/conta/moeda").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content("{\"moeda\":\"JPY\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test void limitadorRespeitaJanelaDeslizante() {
        AtomicLong agora=new AtomicLong(0);
        LimitadorTentativas limitador=new LimitadorTentativas(agora::get);
        for(int i=0;i<3;i++) assertThat(limitador.permitir("k",3,Duration.ofMinutes(1))).isTrue();
        assertThat(limitador.permitir("k",3,Duration.ofMinutes(1))).isFalse();
        agora.addAndGet(Duration.ofMinutes(1).toMillis());
        assertThat(limitador.permitir("k",3,Duration.ofMinutes(1))).isTrue();
        limitador.registrar("f");limitador.registrar("f");
        assertThat(limitador.excedido("f",2,Duration.ofMinutes(1))).isTrue();
        limitador.limpar("f");
        assertThat(limitador.excedido("f",2,Duration.ofMinutes(1))).isFalse();
    }
}
