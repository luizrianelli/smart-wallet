package br.com.smartwallet;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.YearMonth;
import java.util.List;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class FinanceiroController {
    private final ReceitaRepository receitas;
    private final FinanceiroService service;
    private final CambioService cambio;
    public FinanceiroController(ReceitaRepository receitas,FinanceiroService service,CambioService cambio) { this.receitas=receitas;this.service=service;this.cambio=cambio; }
    @GetMapping("/resumo-financeiro")
    public FinanceiroService.Resumo resumo(@AuthenticationPrincipal Jwt jwt,@RequestParam String mes) {
        return service.resumo(WalletController.user(jwt),mes);
    }
    @PutMapping("/carteira/saldo-inicial")
    public Dtos.SaldoInicial saldo(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.SaldoInicial input) {
        return service.definirSaldo(WalletController.user(jwt),input);
    }
    @GetMapping("/receitas")
    public List<Receita> listar(@AuthenticationPrincipal Jwt jwt,@RequestParam String mes) {
        YearMonth m=WalletController.month(mes);
        return receitas.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(WalletController.user(jwt),m.atDay(1),m.plusMonths(1).atDay(1));
    }
    @GetMapping("/receitas/{id}")
    public Receita obter(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) {
        return receitas.findByIdAndUsuarioId(id,WalletController.user(jwt))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Receita não encontrada."));
    }
    @PostMapping("/receitas")
    public ResponseEntity<Receita> criar(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.Despesa input) {
        Receita r=new Receita();r.usuarioId=WalletController.user(jwt);copy(r,input);receitas.save(r);
        return ResponseEntity.created(URI.create("/receitas/"+r.id)).body(r);
    }
    @PutMapping("/receitas/{id}")
    public Receita atualizar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Despesa input) {
        Receita r=obter(jwt,id);copy(r,input);return receitas.save(r);
    }
    @DeleteMapping("/receitas/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) { receitas.delete(obter(jwt,id)); }
    private void copy(Receita r,Dtos.Despesa input) {
        CambioService.Valores v=cambio.aplicar(r.usuarioId,input.valor(),input.moeda(),input.data());
        r.valor=v.valor();r.moedaOriginal=v.moedaOriginal();r.valorOriginal=v.valorOriginal();r.cotacao=v.cotacao();r.data=input.data();r.descricao=input.descricao().trim();r.categoria=input.categoria().trim();
    }
}
