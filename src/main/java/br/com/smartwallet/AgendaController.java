package br.com.smartwallet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/agenda")
public class AgendaController {
    public record Cadastro(@NotBlank @Size(max=250) String descricao,@NotBlank @Size(max=60) String categoria,
        @NotNull DespesaAgendada.Tipo tipo,@NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valor,
        @NotNull @DecimalMin("0") @Digits(integer=13,fraction=2) BigDecimal juros,
        @NotNull LocalDate primeiroVencimento,@Min(1) @Max(600) int parcelas) {}
    public record Pagamento(@NotNull LocalDate vencimento,@NotNull LocalDate pagaEm) {}
    public record ReceitaMensal(@NotBlank @Size(max=250) String descricao,@NotBlank @Size(max=60) String categoria,
        @NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valor,@NotNull LocalDate primeiroVencimento) {}
    public record Vencimento(@NotNull LocalDate vencimento) {}
    private final AgendaService service;
    public AgendaController(AgendaService s){service=s;}
    @GetMapping public List<AgendaService.Conta> listar(@AuthenticationPrincipal Jwt jwt,@RequestParam String mes){return service.listar(WalletController.user(jwt),mes);}
    @PostMapping @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public DespesaAgendada criar(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Cadastro i){return service.criar(WalletController.user(jwt),i);}
    @PostMapping("/receitas") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public DespesaAgendada receita(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ReceitaMensal i){return service.criarReceita(WalletController.user(jwt),i);}
    @PostMapping("/{id}/pagar") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void pagar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Pagamento i){service.pagar(WalletController.user(jwt),id,i.vencimento(),i.pagaEm());}
    @PostMapping("/{id}/desfazer") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void desfazer(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Vencimento i){service.desfazer(WalletController.user(jwt),id,i.vencimento());}
    @PostMapping("/{id}/encerrar") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void encerrar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Vencimento i){service.encerrar(WalletController.user(jwt),id,i.vencimento());}
}
