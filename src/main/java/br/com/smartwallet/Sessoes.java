package br.com.smartwallet;

import java.time.Instant;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

/** Emite os tokens de acesso e confere se cada token ainda vale para o usuário. */
@Component
public class Sessoes {
    static final String EMISSOR="smart-wallet";
    static final String CLAIM_VERSAO="ver";
    static final long DURACAO_SEGUNDOS=3600;
    private final JwtEncoder jwt;
    public Sessoes(JwtEncoder jwt) { this.jwt=jwt; }

    public Dtos.Token emitir(Usuario u) {
        Instant agora=Instant.now();
        JwtClaimsSet claims=JwtClaimsSet.builder().issuer(EMISSOR).subject(u.getId().toString())
            .issuedAt(agora).expiresAt(agora.plusSeconds(DURACAO_SEGUNDOS)).claim(CLAIM_VERSAO,u.getTokenVersao()).build();
        String valor=jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        return new Dtos.Token(valor,"Bearer",DURACAO_SEGUNDOS);
    }

    /**
     * Recusa tokens de contas excluídas e tokens emitidos antes da última troca de senha
     * ou do último "sair de todos os aparelhos".
     */
    static OAuth2TokenValidator<Jwt> validadorDeVersao(UsuarioRepository usuarios) {
        OAuth2TokenValidatorResult recusado=OAuth2TokenValidatorResult.failure(
            new OAuth2Error("invalid_token","Sessão encerrada. Entre novamente.",null));
        return token->{
            Long id;
            try { id=Long.valueOf(token.getSubject()); } catch(RuntimeException e) { return recusado; }
            Object versao=token.getClaims().get(CLAIM_VERSAO);
            if(!(versao instanceof Number numero)) return recusado;
            return usuarios.findById(id)
                .filter(u->u.sessaoValida(numero.intValue()))
                .map(u->OAuth2TokenValidatorResult.success())
                .orElse(recusado);
        };
    }
}
