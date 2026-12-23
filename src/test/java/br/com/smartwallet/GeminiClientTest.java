package br.com.smartwallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.net.http.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GeminiClientTest {
    private ValidatorFactory validators;
    private HttpClient http;
    private GeminiClient client;
    @BeforeEach void setup() {
        validators=Validation.buildDefaultValidatorFactory();
        http=mock(HttpClient.class);
        client=new GeminiClient("chave-secreta-teste","modelo-teste",new ObjectMapper(),validators.getValidator(),http);
    }
    @AfterEach void close() { validators.close(); }
    @SuppressWarnings("unchecked")
    void response(int status,String body) throws Exception {
        HttpResponse<String> response=mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);when(response.body()).thenReturn(body);
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);
    }
    @ParameterizedTest @CsvSource({"400,502","401,502","403,502","404,502","429,503"})
    void diagnosticaHttpSemExporResposta(int upstream,int expected) throws Exception {
        response(upstream,"chave-secreta-teste corpo-sensivel");
        assertThatThrownBy(()->client.analisar("{}"))
            .isInstanceOfSatisfying(ResponseStatusException.class,e->{
                assertThat(e.getStatusCode().value()).isEqualTo(expected);
                assertThat(e.getReason()).contains("HTTP "+upstream).doesNotContain("chave-secreta-teste","corpo-sensivel");
            });
    }
    @Test void validaRespostaRealista() throws Exception {
        String conselho="{\"resumo\":\"Resumo\",\"mudancas\":[{\"categoria\":\"Mercado\",\"diagnostico\":\"Gasto observado\",\"acao\":\"Planejar\"},{\"categoria\":\"Mercado\",\"diagnostico\":\"Gasto observado\",\"acao\":\"Comparar\"},{\"categoria\":\"Mercado\",\"diagnostico\":\"Gasto observado\",\"acao\":\"Revisar\"}]}";
        response(200,new ObjectMapper().writeValueAsString(java.util.Map.of("candidates",java.util.List.of(java.util.Map.of(
            "finishReason","STOP","content",java.util.Map.of("parts",java.util.List.of(java.util.Map.of("text",conselho))))))));
        assertThat(client.analisar("{}").mudancas()).hasSize(3);
    }
    @SuppressWarnings("unchecked")
    @Test void trocaParaModeloDeReservaQuandoOConfiguradoNaoExiste() throws Exception {
        String conselho="{\"resumo\":\"R\",\"mudancas\":[{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"},{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"},{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"}]}";
        String ok=new ObjectMapper().writeValueAsString(java.util.Map.of("candidates",java.util.List.of(java.util.Map.of(
            "finishReason","STOP","content",java.util.Map.of("parts",java.util.List.of(java.util.Map.of("text",conselho)))))));
        HttpResponse<String> naoExiste=mock(HttpResponse.class);when(naoExiste.statusCode()).thenReturn(404);
        HttpResponse<String> sucesso=mock(HttpResponse.class);when(sucesso.statusCode()).thenReturn(200);when(sucesso.body()).thenReturn(ok);
        java.util.List<String> chamados=new java.util.ArrayList<>();
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenAnswer(inv->{
            String url=inv.getArgument(0,HttpRequest.class).uri().toString();chamados.add(url);
            return url.contains("/models/"+GeminiClient.RESERVAS.get(1)+":")?sucesso:naoExiste;});
        assertThat(client.analisar("{}").mudancas()).hasSize(3);
        assertThat(chamados).hasSize(3);
        chamados.clear();
        client.analisar("{}");
        assertThat(chamados).hasSize(1).first().asString().contains(GeminiClient.RESERVAS.get(1));
    }
    @SuppressWarnings("unchecked")
    @Test void usaOutroModeloQuandoOGoogleEstaSobrecarregado() throws Exception {
        String conselho="{\"resumo\":\"R\",\"mudancas\":[{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"},{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"},{\"categoria\":\"A\",\"diagnostico\":\"B\",\"acao\":\"C\"}]}";
        String ok=new ObjectMapper().writeValueAsString(java.util.Map.of("candidates",java.util.List.of(java.util.Map.of(
            "finishReason","STOP","content",java.util.Map.of("parts",java.util.List.of(java.util.Map.of("text",conselho)))))));
        HttpResponse<String> cheio=mock(HttpResponse.class);when(cheio.statusCode()).thenReturn(503);
        HttpResponse<String> sucesso=mock(HttpResponse.class);when(sucesso.statusCode()).thenReturn(200);when(sucesso.body()).thenReturn(ok);
        java.util.List<String> chamados=new java.util.ArrayList<>();
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenAnswer(inv->{
            String url=inv.getArgument(0,HttpRequest.class).uri().toString();chamados.add(url);
            return url.contains("/models/modelo-teste:")?cheio:sucesso;});
        assertThat(client.analisar("{}").mudancas()).hasSize(3);
        chamados.clear();client.analisar("{}");
        assertThat(chamados.get(0)).contains("/models/modelo-teste:");
    }
    @Test void avisaQuandoTodosOsModelosEstaoSobrecarregados() throws Exception {
        response(503,"corpo");
        assertThatThrownBy(()->client.analisar("{}")).isInstanceOfSatisfying(ResponseStatusException.class,e->{
            assertThat(e.getStatusCode().value()).isEqualTo(503);
            assertThat(e.getReason()).contains("sobrecarregada");});
    }
    @Test void diagnosticaTimeout() throws Exception {
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenThrow(new HttpTimeoutException("segredo"));
        assertThatThrownBy(()->client.analisar("{}" )).isInstanceOfSatisfying(ResponseStatusException.class,e->
            assertThat(e.getStatusCode().value()).isEqualTo(503));
    }
    @Test void cancelaQuandoARespostaTravaAlemDoPrazoTotal() throws Exception {
        client.prazoTotal=java.time.Duration.ofMillis(400);client.prazoPorModelo=java.time.Duration.ofMillis(150);
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenAnswer(inv->{
            Thread.sleep(60_000);return null;});
        long inicio=System.nanoTime();
        assertThatThrownBy(()->client.analisar("{}")).isInstanceOfSatisfying(ResponseStatusException.class,e->
            assertThat(e.getStatusCode().value()).isEqualTo(503));
        assertThat((System.nanoTime()-inicio)/1_000_000).isLessThan(5_000);
        assertThatThrownBy(()->client.conversar("{}","Oi")).isInstanceOfSatisfying(ResponseStatusException.class,e->
            assertThat(e.getStatusCode().value()).isEqualTo(503));
    }
    @Test void mensagemDoTelegramNaoEsperaAIaLenta() throws Exception {
        client.prazoLancamento=java.time.Duration.ofMillis(200);
        when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenAnswer(inv->{
            Thread.sleep(60_000);return null;});
        long inicio=System.nanoTime();
        assertThatThrownBy(()->client.interpretarLancamento("uber 18",java.time.LocalDate.now(),java.util.List.of("Uber")));
        assertThat((System.nanoTime()-inicio)/1_000_000).isLessThan(3_000);
    }
    @Test void rejeitaJsonInvalido() throws Exception {
        response(200,"{invalid");
        assertThatThrownBy(()->client.analisar("{}")).isInstanceOfSatisfying(ResponseStatusException.class,e->
            assertThat(e.getReason()).contains("JSON inválido"));
    }
    @Test void diagnosticaRespostaIncompleta() throws Exception {
        response(200,"{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}");
        assertThatThrownBy(()->client.analisar("{}")).isInstanceOfSatisfying(ResponseStatusException.class,e->
            assertThat(e.getReason()).contains("limite de saída"));
    }
    @Test void conversaUsaRespostaGeradaPeloProvedor() throws Exception {
        String answer="A compra ultrapassa o saldo informado em R$ 1,00.";
        String inner=new ObjectMapper().writeValueAsString(java.util.Map.of("resposta",answer));
        response(200,new ObjectMapper().writeValueAsString(java.util.Map.of("candidates",java.util.List.of(java.util.Map.of(
            "finishReason","STOP","content",java.util.Map.of("parts",java.util.List.of(java.util.Map.of("text",inner))))))));
        assertThat(client.conversar("{\"saldo\":8000}","{\"mensagem\":\"Posso comprar por 8001?\"}")).isEqualTo(answer);
        var captor=org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(captor.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        assertThat(captor.getValue().uri().toString()).endsWith("modelo-teste:generateContent");
        assertThat(captor.getValue().headers().firstValue("x-goog-api-key")).contains("chave-secreta-teste");
    }
    @Test void conversaRejeitaRespostaVaziaEExplicaLimite() throws Exception {
        response(200,"{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"{\\\"resposta\\\":\\\"\\\"}\"}]}}]}");
        assertThatThrownBy(()->client.conversar("{}","{}" )).isInstanceOf(ResponseStatusException.class);
        response(429,"mensagem privada");
        assertThatThrownBy(()->client.conversar("{}","{}" )).isInstanceOfSatisfying(ResponseStatusException.class,e->{
            assertThat(e.getStatusCode().value()).isEqualTo(503);assertThat(e.getReason()).doesNotContain("mensagem privada");
        });
    }
}
