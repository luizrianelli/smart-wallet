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
        Transacao t=new Transacao(); t.usuarioId=user(jwt); copy(t,input); transacoes.save(t);
        return ResponseEntity.created(URI.create("/transacoes/"+t.id)).body(t);
    }
    @PutMapping("/transacoes/{id}")
    public Transacao atualizar(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Despesa input) {
        Transacao t=obter(jwt,id);copy(t,input);return transacoes.save(t);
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
        MetaFinanceira m=new MetaFinanceira();m.usuarioId=user(jwt);copy(m,input);metas.save(m);
        return ResponseEntity.created(URI.create("/metas/"+m.id)).body(m);
    }
    @PutMapping("/metas/{id}")
    public MetaFinanceira atualizarMeta(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id,@Valid @RequestBody Dtos.Meta input) {
        MetaFinanceira m=meta(jwt,id);copy(m,input);return metas.save(m);
    }
    @DeleteMapping("/metas/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removerMeta(@AuthenticationPrincipal Jwt jwt,@PathVariable Long id) { metas.delete(meta(jwt,id)); }
    private void copy(Transacao t,Dtos.Despesa i) {
        CambioService.Valores v=cambio.aplicar(t.usuarioId,i.valor(),i.moeda(),i.data());
        t.valor=v.valor();t.moedaOriginal=v.moedaOriginal();t.valorOriginal=v.valorOriginal();t.cotacao=v.cotacao();
        t.data=i.data();t.descricao=i.descricao().trim();t.categoria=i.categoria().trim();
    }
    private static void copy(MetaFinanceira m,Dtos.Meta i) {
        m.titulo=i.titulo().trim();m.valorAlvo=i.valorAlvo();m.valorAtual=i.valorAtual();m.prazo=i.prazo();
    }
    private static ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Registro não encontrado."); }
}
