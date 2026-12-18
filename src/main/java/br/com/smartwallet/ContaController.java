package br.com.smartwallet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Segurança da própria conta: dados, troca de senha, encerrar sessões e excluir a conta (LGPD). */
@RestController @RequestMapping("/conta")
public class ContaController {
    private static final Logger log=LoggerFactory.getLogger(ContaController.class);
    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final Sessoes sessoes;
    private final ProtecaoAbuso protecao;
    private final PagamentoRepository pagamentos;
    private final AgendaRepository agendas;
    private final TransacaoRepository transacoes;
    private final ReceitaRepository receitas;
    private final MetaRepository metas;
    private final AnaliseRepository analises;

    public ContaController(UsuarioRepository usuarios,PasswordEncoder passwords,Sessoes sessoes,ProtecaoAbuso protecao,
            PagamentoRepository pagamentos,AgendaRepository agendas,TransacaoRepository transacoes,
            ReceitaRepository receitas,MetaRepository metas,AnaliseRepository analises) {
        this.usuarios=usuarios;this.passwords=passwords;this.sessoes=sessoes;this.protecao=protecao;
        this.pagamentos=pagamentos;this.agendas=agendas;this.transacoes=transacoes;
        this.receitas=receitas;this.metas=metas;this.analises=analises;
    }

    @GetMapping
    public Dtos.Conta dados(@AuthenticationPrincipal Jwt jwt) {
        Usuario u=usuario(jwt);
        return new Dtos.Conta(u.nome,u.email,u.moeda);
    }

    /** Moeda da conta (BRL, EUR ou USD): muda só como os valores são mostrados, sem converter. */
    @PutMapping("/moeda") @Transactional
    public Dtos.Conta moeda(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.Moeda input) {
        Usuario u=usuario(jwt);u.moeda=input.moeda();usuarios.saveAndFlush(u);
        return new Dtos.Conta(u.nome,u.email,u.moeda);
    }

    /** Troca a senha e encerra todas as outras sessões; devolve um token novo para este aparelho. */
    @PutMapping("/senha") @Transactional
    public Dtos.Token trocarSenha(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.TrocaSenha input,HttpServletRequest request) {
        Usuario u=usuario(jwt);
        confirmarSenha(u,input.senhaAtual(),request);
        RegraSenha.exigirForte(input.novaSenha());
        if(passwords.matches(input.novaSenha(),u.senhaHash))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A nova senha precisa ser diferente da atual.");
        u.senhaHash=passwords.encode(input.novaSenha());
        u.tokenVersao++;
        usuarios.saveAndFlush(u);
        log.info("Senha alterada; usuario={}",u.id);
        return sessoes.emitir(u);
    }

    /** Invalida todos os tokens desta conta, inclusive o atual. */
    @PostMapping("/sair-de-todos") @ResponseStatus(HttpStatus.NO_CONTENT) @Transactional
    public void sairDeTodos(@AuthenticationPrincipal Jwt jwt) {
        Usuario u=usuario(jwt);
        u.tokenVersao++;
        usuarios.saveAndFlush(u);
        log.info("Sessões encerradas em todos os aparelhos; usuario={}",u.id);
    }

    /** Exclui a conta e todos os registros dela. Não há como desfazer. */
    @PostMapping("/excluir") @ResponseStatus(HttpStatus.NO_CONTENT) @Transactional
    public void excluir(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Dtos.ConfirmaSenha input,HttpServletRequest request) {
        Usuario u=usuario(jwt);
        confirmarSenha(u,input.senha(),request);
        Long id=u.id;
        pagamentos.excluirDoUsuario(id);
        agendas.excluirDoUsuario(id);
        transacoes.excluirDoUsuario(id);
        receitas.excluirDoUsuario(id);
        metas.excluirDoUsuario(id);
        analises.excluirDoUsuario(id);
        usuarios.deleteById(id);
        usuarios.flush();
        log.info("Conta excluída; usuario={}",id);
    }

    private Usuario usuario(Jwt jwt) {
        return usuarios.findById(WalletController.user(jwt))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Sessão encerrada. Entre novamente."));
    }

    private void confirmarSenha(Usuario u,String senha,HttpServletRequest request) {
        protecao.exigirContaLiberada(u.email);
        if(AuthController.senhaLongaDemais(senha) || !passwords.matches(senha,u.senhaHash)) {
            protecao.senhaErrada(u.email,request.getRemoteAddr());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Senha atual incorreta.");
        }
        protecao.senhaCorreta(u.email);
    }
}
