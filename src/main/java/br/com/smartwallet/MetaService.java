package br.com.smartwallet;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MetaService {
    private static final BigDecimal MAXIMO=new BigDecimal("9999999999999.99");
    private final MetaRepository metas;
    public MetaService(MetaRepository metas) { this.metas=metas; }
    @Transactional
    public MetaFinanceira adicionar(Long usuario,Long id,BigDecimal valor) {
        int alteradas=metas.adicionarValor(id,usuario,valor,MAXIMO.subtract(valor));
        MetaFinanceira meta=metas.findByIdAndUsuarioId(id,usuario)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Meta não encontrada."));
        if(alteradas==0) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"O total da meta ultrapassaria o limite permitido.");
        return meta;
    }
}
