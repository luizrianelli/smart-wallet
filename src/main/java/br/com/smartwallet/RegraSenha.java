package br.com.smartwallet;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Regra de senha forte: pelo menos 8 caracteres, com letra maiúscula, letra minúscula, número e símbolo.
 * O limite técnico de 72 bytes vem do BCrypt (o que passar disso seria ignorado).
 */
final class RegraSenha {
    static final int MINIMO=8;
    static final String MENSAGEM="A senha precisa ter pelo menos 8 caracteres, com letra maiúscula, letra minúscula, número e símbolo (ex.: ! @ # $ %).";
    private static final Pattern MAIUSCULA=Pattern.compile("\\p{Lu}");
    private static final Pattern MINUSCULA=Pattern.compile("\\p{Ll}");
    private static final Pattern NUMERO=Pattern.compile("\\d");
    private static final Pattern SIMBOLO=Pattern.compile("[^\\p{L}\\p{N}\\s]");
    private RegraSenha() {}

    static boolean forte(String senha) {
        return senha!=null && senha.codePointCount(0,senha.length())>=MINIMO
            && MAIUSCULA.matcher(senha).find() && MINUSCULA.matcher(senha).find()
            && NUMERO.matcher(senha).find() && SIMBOLO.matcher(senha).find();
    }

    static void exigirForte(String senha) {
        if(!forte(senha)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,MENSAGEM);
        if(senha.getBytes(StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A senha ficou longa demais. Use uma senha mais curta.");
    }
}
