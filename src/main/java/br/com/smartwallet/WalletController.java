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
public class WalletController {
    private final TransacaoRepository transacoes;
    private final MetaRepository metas;
    private final CambioService cambio;
    public WalletController(TransacaoRepository transacoes,MetaRepository metas,CambioService cambio) { this.transacoes=transacoes;this.metas=metas;this.cambio=cambio; }
    static Long user(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }
    static YearMonth month(String value) {
        try {
            if(!value.matches("[0-9]{4}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException();
            YearMonth mes=YearMonth.parse(value);
            if(mes.getYear()<1900 || mes.getYear()>9998) throw new IllegalArgumentException();
            return mes;
        } catch(Exception e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Mês deve usar AAAA-MM, entre 1900 e 9998."); }
    }
    @GetMapping("/transacoes")
    public List<Transacao> listar(@AuthenticationPrincipal Jwt jwt,@RequestParam String mes) {
        YearMonth m=month(mes);
        return transacoes.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(user(jwt),m.atDay(1),m.plusMonths(1).atDay(1));
    }
    @GetMapping("/transacoes/{id}")
    public Transacao obter(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) {
        return transacoes.findByIdAndUsuarioId(id,user(jwt)).orElseThrow(WalletController::notFound);
    }
    @PostMapping("/transacoes")
    public ResponseEntity<Transacao> criar(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.Despesa input) {
        Transacao t=new Transacao(user(jwt));
        preencher(t,input);
        transacoes.save(t);
        return ResponseEntity.created(URI.create("/transacoes/"+t.getId())).body(t);
    }
    @PutMapping("/transacoes/{id}")
    public Transacao atualizar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Despesa input) {
        Transacao t=obter(jwt,id);
        preencher(t,input);
        return transacoes.save(t);
    }
    @DeleteMapping("/transacoes/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remover(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) { transacoes.delete(obter(jwt,id)); }
    @GetMapping("/metas")
    public List<MetaFinanceira> metas(@AuthenticationPrincipal Jwt jwt) { return metas.findByUsuarioIdOrderByPrazoAscIdAsc(user(jwt)); }
    @GetMapping("/metas/{id}")
    public MetaFinanceira meta(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) {
        return metas.findByIdAndUsuarioId(id,user(jwt)).orElseThrow(WalletController::notFound);
    }
    @PostMapping("/metas")
    public ResponseEntity<MetaFinanceira> criarMeta(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.Meta input) {
        MetaFinanceira m=new MetaFinanceira(user(jwt));
        preencher(m,input);
        metas.save(m);
        return ResponseEntity.created(URI.create("/metas/"+m.getId())).body(m);
    }
    @PutMapping("/metas/{id}")
    public MetaFinanceira atualizarMeta(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Meta input) {
        MetaFinanceira m=meta(jwt,id);
        preencher(m,input);
        return metas.save(m);
    }
    @DeleteMapping("/metas/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removerMeta(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) { metas.delete(meta(jwt,id)); }
    /** Converte o valor para a moeda da conta (se veio em outra) e preenche o lançamento. Usado também por receitas. */
    static void preencher(Lancamento l,Dtos.Despesa i,CambioService cambio) {
        l.atualizar(cambio.aplicar(l.getUsuarioId(),i.valor(),i.moeda(),i.data()),i.data(),i.descricao(),i.categoria());
    }
    private void preencher(Transacao t,Dtos.Despesa i) { preencher(t,i,cambio); }
    private static void preencher(MetaFinanceira m,Dtos.Meta i) {
        m.atualizar(i.titulo(),i.valorAlvo(),i.valorAtual(),i.prazo());
    }
    private static ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Registro não encontrado."); }
}
