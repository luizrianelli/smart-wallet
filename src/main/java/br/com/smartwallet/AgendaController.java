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
        @NotNull LocalDate primeiroVencimento,@Min(1) @Max(600) int parcelas,@Pattern(regexp="[A-Za-z]{3}") String moeda) {
        public Cadastro(String descricao,String categoria,DespesaAgendada.Tipo tipo,BigDecimal valor,BigDecimal juros,LocalDate primeiroVencimento,int parcelas) {
            this(descricao,categoria,tipo,valor,juros,primeiroVencimento,parcelas,null);
        }
    }
    public record Pagamento(@NotNull LocalDate vencimento,@NotNull LocalDate pagaEm) {}
    public record ReceitaMensal(@NotBlank @Size(max=250) String descricao,@NotBlank @Size(max=60) String categoria,
        @NotNull @DecimalMin("0.01") @Digits(integer=13,fraction=2) BigDecimal valor,@NotNull LocalDate primeiroVencimento,
        @Pattern(regexp="[A-Za-z]{3}") String moeda) {
        public ReceitaMensal(String descricao,String categoria,BigDecimal valor,LocalDate primeiroVencimento) { this(descricao,categoria,valor,primeiroVencimento,null); }
    }
    public record Vencimento(@NotNull LocalDate vencimento) {}
    private final AgendaService service;
    private final CambioService cambio;
    public AgendaController(AgendaService s,CambioService cambio){service=s;this.cambio=cambio;}
    /** Contas agendadas em outra moeda são convertidas uma vez, pela cotação do dia do cadastro. */
    private java.math.BigDecimal converter(Long user,java.math.BigDecimal v,String moeda){
        return v==null||v.signum()==0?v:cambio.aplicar(user,v,moeda,null).valor();
    }
    @GetMapping public List<AgendaService.Conta> listar(@AuthenticationPrincipal Jwt jwt,@RequestParam String mes){return service.listar(WalletController.user(jwt),mes);}
    @PostMapping @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public DespesaAgendada criar(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Cadastro i){
        Long u=WalletController.user(jwt);
        Cadastro c=new Cadastro(i.descricao(),i.categoria(),i.tipo(),converter(u,i.valor(),i.moeda()),converter(u,i.juros(),i.moeda()),i.primeiroVencimento(),i.parcelas());
        return service.criar(u,c);}
    @PostMapping("/receitas") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public DespesaAgendada receita(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ReceitaMensal i){
        Long u=WalletController.user(jwt);
        return service.criarReceita(u,new ReceitaMensal(i.descricao(),i.categoria(),converter(u,i.valor(),i.moeda()),i.primeiroVencimento()));}
    @PostMapping("/{id}/pagar") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void pagar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Pagamento i){service.pagar(WalletController.user(jwt),id,i.vencimento(),i.pagaEm());}
    @PostMapping("/{id}/desfazer") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void desfazer(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Vencimento i){service.desfazer(WalletController.user(jwt),id,i.vencimento());}
    @PostMapping("/{id}/encerrar") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void encerrar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Vencimento i){service.encerrar(WalletController.user(jwt),id,i.vencimento());}
}
