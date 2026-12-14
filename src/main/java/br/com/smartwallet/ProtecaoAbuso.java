package br.com.smartwallet;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Regras contra abuso: força bruta de senha, criação em massa de contas e uso excessivo da IA.
 * Os limites vêm de app.seguranca.* (veja application.yml).
 */
@Component
public class ProtecaoAbuso {
    private static final Logger log=LoggerFactory.getLogger(ProtecaoAbuso.class);
    private static final Duration JANELA_LOGIN=Duration.ofMinutes(15);
    private static final Duration JANELA_CADASTRO=Duration.ofHours(1);
    private static final Duration JANELA_IA=Duration.ofHours(1);
    private final LimitadorTentativas limitador;
    private final int loginPorIp,cadastroPorIp,falhasPorConta,iaPorUsuario;

    public ProtecaoAbuso(LimitadorTentativas limitador,
            @Value("${app.seguranca.login-por-ip:20}") int loginPorIp,
            @Value("${app.seguranca.cadastro-por-ip:5}") int cadastroPorIp,
            @Value("${app.seguranca.falhas-por-conta:5}") int falhasPorConta,
            @Value("${app.seguranca.ia-por-usuario:30}") int iaPorUsuario) {
        this.limitador=limitador;this.loginPorIp=loginPorIp;this.cadastroPorIp=cadastroPorIp;
        this.falhasPorConta=falhasPorConta;this.iaPorUsuario=iaPorUsuario;
    }

    public void tentativaDeLogin(String ip) {
        if(!limitador.permitir("login-ip:"+ip,loginPorIp,JANELA_LOGIN)) {
            log.warn("Limite de login por IP atingido; ip={}",ip);
            throw muitasTentativas("Muitas tentativas de entrada deste aparelho. Aguarde 15 minutos e tente novamente.");
        }
    }

    public void tentativaDeCadastro(String ip) {
        if(!limitador.permitir("cadastro-ip:"+ip,cadastroPorIp,JANELA_CADASTRO)) {
            log.warn("Limite de cadastro por IP atingido; ip={}",ip);
            throw muitasTentativas("Muitas contas criadas a partir deste aparelho. Tente novamente em uma hora.");
        }
    }

    /** Bloqueia a conta por 15 minutos depois de várias senhas erradas seguidas. */
    public void exigirContaLiberada(String conta) {
        if(limitador.excedido("falhas:"+conta,falhasPorConta,JANELA_LOGIN))
            throw muitasTentativas("Por segurança, esta conta ficou bloqueada por 15 minutos após várias senhas erradas.");
    }

    public void senhaErrada(String conta,String ip) {
        limitador.registrar("falhas:"+conta);
        log.warn("Senha incorreta; ip={}",ip);
    }

    public void senhaCorreta(String conta) { limitador.limpar("falhas:"+conta); }

    public void usoDaIa(Long usuario) {
        if(!limitador.permitir("ia:"+usuario,iaPorUsuario,JANELA_IA))
            throw muitasTentativas("Você atingiu o limite de "+iaPorUsuario+" consultas à IA por hora. Tente novamente mais tarde.");
    }

    private static ResponseStatusException muitasTentativas(String mensagem) {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,mensagem);
    }
}
