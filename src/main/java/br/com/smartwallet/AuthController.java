package br.com.smartwallet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/auth")
public class AuthController {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwords;
    private final Sessoes sessoes;
    private final ProtecaoAbuso protecao;
    /** Hash usado quando o e-mail não existe, para o login levar o mesmo tempo e não revelar contas. */
    private final String hashFicticio;

    public AuthController(UsuarioRepository usuarios,PasswordEncoder passwords,Sessoes sessoes,ProtecaoAbuso protecao) {
        this.usuarios=usuarios;this.passwords=passwords;this.sessoes=sessoes;this.protecao=protecao;
        this.hashFicticio=passwords.encode("hash-ficticio-para-tempo-constante");
    }

    static String normalizarEmail(String email) { return email.trim().toLowerCase(Locale.ROOT); }
    static boolean senhaLongaDemais(String senha) { return senha.getBytes(StandardCharsets.UTF_8).length>72; }

    @PostMapping("/cadastro")
    public ResponseEntity<Dtos.Token> cadastrar(@Valid @RequestBody Dtos.Cadastro input,HttpServletRequest request) {
        protecao.tentativaDeCadastro(request.getRemoteAddr());
        if(senhaLongaDemais(input.senha()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Senha deve ter no máximo 72 bytes UTF-8.");
        String email=normalizarEmail(input.email());
        if(usuarios.findByEmail(email).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT,"E-mail já cadastrado.");
        Usuario u=new Usuario();u.nome=input.nome().trim();u.email=email;u.senhaHash=passwords.encode(input.senha());
        usuarios.saveAndFlush(u);
        return ResponseEntity.status(HttpStatus.CREATED).body(sessoes.emitir(u));
    }

    @PostMapping("/login")
    public Dtos.Token login(@Valid @RequestBody Dtos.Login input,HttpServletRequest request) {
        String ip=request.getRemoteAddr();
        protecao.tentativaDeLogin(ip);
        String email=normalizarEmail(input.email());
        protecao.exigirContaLiberada(email);
        Optional<Usuario> encontrado=usuarios.findByEmail(email);
        boolean confere=!senhaLongaDemais(input.senha())
            && passwords.matches(input.senha(),encontrado.map(u->u.senhaHash).orElse(hashFicticio))
            && encontrado.isPresent();
        if(!confere) {
            protecao.senhaErrada(email,ip);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Credenciais inválidas.");
        }
        protecao.senhaCorreta(email);
        return sessoes.emitir(encontrado.get());
    }
}
