package br.com.smartwallet;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AnaliseService {
    public record DespesaIA(BigDecimal valor,LocalDate data,String descricao,String categoria) {}
    public record Resultado(Long id,String mes,BigDecimal total,Map<String,BigDecimal> totaisPorCategoria,
        GeminiClient.Conselho conselho,Instant criadaEm,boolean reutilizada) {}
    private final TransacaoRepository transacoes;
    private final AnaliseRepository analises;
    private final GeminiClient gemini;
    private final ObjectMapper mapper;
    private final UsuarioRepository usuarios;
    public AnaliseService(TransacaoRepository transacoes,AnaliseRepository analises,GeminiClient gemini,ObjectMapper mapper,UsuarioRepository usuarios) {
        this.transacoes=transacoes;this.analises=analises;this.gemini=gemini;this.mapper=mapper;this.usuarios=usuarios;
    }
    public Resultado analisar(Long usuario,String mes) {
        YearMonth m=WalletController.month(mes);
        List<Transacao> despesas=transacoes.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(usuario,m.atDay(1),m.plusMonths(1).atDay(1));
        if(despesas.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Não há despesas neste mês.");
        if(despesas.size()>2000) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"O limite da análise é de 2000 despesas por mês.");
        List<DespesaIA> limpas=despesas.stream().map(t->new DespesaIA(t.getValor(),t.getData(),t.getDescricao(),t.getCategoria())).toList();
        Map<String,BigDecimal> categorias=new TreeMap<>();
        despesas.forEach(t->categorias.merge(t.getCategoria(),t.getValor(),BigDecimal::add));
        BigDecimal total=despesas.stream().map(Transacao::getValor).reduce(BigDecimal.ZERO,BigDecimal::add);
        try {
            String json=mapper.writeValueAsString(new TreeMap<>(Map.of("mes",mes,"moeda",usuarios.findById(usuario).map(Usuario::getMoeda).orElse("BRL"),"total",total,"totaisPorCategoria",categorias,"despesas",limpas)));
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
            Optional<AnaliseFinanceira> existente=analises.findFirstByUsuarioIdAndMesAndFingerprintOrderByCriadaEmDesc(usuario,mes,hash);
            if(existente.isPresent()) {
                AnaliseFinanceira a=existente.get();
                return new Resultado(a.getId(),mes,total,categorias,mapper.readValue(a.getConselho(),GeminiClient.Conselho.class),a.getCriadaEm(),true);
            }
            GeminiClient.Conselho conselho=gemini.analisar(json);
            AnaliseFinanceira a=new AnaliseFinanceira(usuario,mes,hash,mapper.writeValueAsString(conselho));
            analises.saveAndFlush(a);
            return new Resultado(a.getId(),mes,total,categorias,conselho,a.getCriadaEm(),false);
        } catch(ResponseStatusException e) { throw e;
        } catch(Exception e) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Falha ao processar ou salvar análise."); }
    }
}
