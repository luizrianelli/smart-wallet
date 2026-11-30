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
    public FinanceiroController(ReceitaRepository receitas,FinanceiroService service) { this.receitas=receitas;this.service=service; }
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
    private static void copy(Receita r,Dtos.Despesa input) {
        r.valor=input.valor();r.data=input.data();r.descricao=input.descricao().trim();r.categoria=input.categoria().trim();
    }
}
