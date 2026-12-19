package br.com.smartwallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Converte valores digitados em outra moeda para a moeda da conta, pela cotação do dia do lançamento
 * (Banco Central Europeu, via api.frankfurter.dev — gratuita e sem chave).
 */
@Service
public class CambioService {
    private static final Logger log=LoggerFactory.getLogger(CambioService.class);
    public static final Set<String> MOEDAS=Set.of("BRL","USD","EUR","GBP","JPY","CAD","AUD","CHF","CNY","MXN","INR","KRW","ZAR","TRY",
        "SEK","NOK","DKK","PLN","CZK","HUF","RON","ISK","ILS","NZD","SGD","HKD","IDR","MYR","PHP","THB");
    public record Valores(BigDecimal valor,String moedaOriginal,BigDecimal valorOriginal,BigDecimal cotacao) {}
    private final UsuarioRepository usuarios;
    private final ObjectMapper mapper;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Map<String,BigDecimal> cache=new ConcurrentHashMap<>();

    public CambioService(UsuarioRepository usuarios,ObjectMapper mapper) { this.usuarios=usuarios;this.mapper=mapper; }

    public String moedaDaConta(Long usuario) { return usuarios.findById(usuario).map(Usuario::getMoeda).orElse("BRL"); }

    /** Sem moeda ou na moeda da conta: devolve o valor como veio. Em outra moeda: converte e guarda o original. */
    public Valores aplicar(Long usuario,BigDecimal valor,String moeda,LocalDate data) {
        String conta=moedaDaConta(usuario);
        if(valor==null || moeda==null || moeda.isBlank() || moeda.equalsIgnoreCase(conta)) return new Valores(valor,null,null,null);
        String de=moeda.trim().toUpperCase();
        if(!MOEDAS.contains(de)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Moeda não suportada: "+de+".");
        BigDecimal cotacao=cotacao(de,conta,data);
        BigDecimal convertido=valor.multiply(cotacao).setScale(2,RoundingMode.HALF_UP);
        if(convertido.signum()<=0) convertido=new BigDecimal("0.01");
        return new Valores(convertido,de,valor,cotacao);
    }

    BigDecimal cotacao(String de,String para,LocalDate data) {
        LocalDate hoje=LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        String dia=data==null||!data.isBefore(hoje)?"latest":data.toString();
        String chave=de+">"+para+"@"+(dia.equals("latest")?hoje+"*":dia);
        BigDecimal emCache=cache.get(chave);
        if(emCache!=null) return emCache;
        try {
            HttpRequest req=HttpRequest.newBuilder(URI.create("https://api.frankfurter.dev/v1/"+dia+"?base="+de+"&symbols="+para))
                .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString());
            if(res.statusCode()!=200) throw new IllegalStateException("HTTP "+res.statusCode());
            JsonNode taxa=mapper.readTree(res.body()).path("rates").path(para);
            if(!taxa.isNumber()) throw new IllegalStateException("Sem cotação");
            BigDecimal valor=taxa.decimalValue();
            if(cache.size()>5000) cache.clear();
            cache.put(chave,valor);
            return valor;
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw indisponivel();
        } catch(Exception e) { log.warn("Falha ao consultar cotação {}>{}; tipo={}",de,para,e.getClass().getSimpleName()); throw indisponivel(); }
    }

    private static ResponseStatusException indisponivel() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Não foi possível consultar a cotação agora. Tente de novo ou registre na moeda da conta.");
    }
}
