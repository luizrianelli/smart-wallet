package br.com.smartwallet;

import jakarta.validation.Valid;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/auth")
public class AuthController {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    public AuthController(UsuarioRepository usuarios,PasswordEncoder passwords,JwtEncoder jwt) {
        this.usuarios=usuarios;this.passwords=passwords;this.jwt=jwt;
    }
    @PostMapping("/cadastro")
    public ResponseEntity<Dtos.Token> cadastrar(@Valid @RequestBody Dtos.Cadastro input) {
        if(input.senha().getBytes(StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Senha deve ter no máximo 72 bytes UTF-8.");
        String email=input.email().trim().toLowerCase(Locale.ROOT);
        if(usuarios.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT,"E-mail já cadastrado.");
        Usuario u=new Usuario();u.nome=input.nome().trim();u.email=email;u.senhaHash=passwords.encode(input.senha());
        usuarios.saveAndFlush(u);
        return ResponseEntity.status(HttpStatus.CREATED).body(token(u));
    }
    @PostMapping("/login")
    public Dtos.Token login(@Valid @RequestBody Dtos.Login input) {
        Usuario u=usuarios.findByEmail(input.email().trim().toLowerCase(Locale.ROOT))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciais inválidas."));
        if(input.senha().getBytes(StandardCharsets.UTF_8).length>72 || !passwords.matches(input.senha(),u.senhaHash))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciais inválidas.");
        return token(u);
    }
    private Dtos.Token token(Usuario u) {
        Instant now=Instant.now();
        JwtClaimsSet claims=JwtClaimsSet.builder().issuer("smart-wallet").subject(u.id.toString())
            .issuedAt(now).expiresAt(now.plusSeconds(3600)).build();
        String value=jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        return new Dtos.Token(value,"Bearer",3600);
    }
}
