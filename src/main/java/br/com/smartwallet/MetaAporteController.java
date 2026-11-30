package br.com.smartwallet;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class MetaAporteController {
    private final MetaService service;
    public MetaAporteController(MetaService service) { this.service=service; }
    @PostMapping("/metas/{id}/aportes")
    public MetaFinanceira adicionar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Aporte input) {
        return service.adicionar(WalletController.user(jwt),id,input.valor());
    }
}
