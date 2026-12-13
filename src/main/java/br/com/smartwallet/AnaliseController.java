package br.com.smartwallet;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class AnaliseController {
    private final AnaliseService service;
    private final ProtecaoAbuso protecao;
    public AnaliseController(AnaliseService service,ProtecaoAbuso protecao) { this.service=service;this.protecao=protecao; }
    @GetMapping("/analise-financeira/{mes}")
    public ResponseEntity<AnaliseService.Resultado> analisar(@AuthenticationPrincipal Jwt jwt,@PathVariable String mes) {
        protecao.usoDaIa(WalletController.user(jwt));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.analisar(WalletController.user(jwt),mes));
    }
}
