package br.com.smartwallet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class ChatConsultaController {
    public enum Papel { USUARIO, ASSISTENTE }
    public record Historico(@NotNull Papel papel,@NotBlank @Size(max=3000) String texto) {}
    public record Pergunta(@NotBlank @Size(max=2000) String mensagem,@Size(max=12) List<@NotNull @Valid Historico> historico) {}
    public record Resposta(String resposta,String referencia,BigDecimal saldoConsultado,Instant respondidaEm) {}
    private final ChatConsultaService service;
    private final ProtecaoAbuso protecao;
    public ChatConsultaController(ChatConsultaService service,ProtecaoAbuso protecao){this.service=service;this.protecao=protecao;}
    @PostMapping("/chat/consulta")
    public Resposta responder(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Pergunta pergunta){
        protecao.usoDaIa(WalletController.user(jwt));
        return service.responder(WalletController.user(jwt),pergunta);
    }
}
