package br.com.smartwallet;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class AnaliseController {
    private final AnaliseService service;
    public AnaliseController(AnaliseService service) { this.service=service; }
    @GetMapping("/analise-financeira/{mes}")
    public ResponseEntity<AnaliseService.Resultado> analisar(@AuthenticationPrincipal Jwt jwt,@PathVariable String mes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.analisar(WalletController.user(jwt),mes));
    }
}
