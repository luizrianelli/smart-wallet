package br.com.smartwallet;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatConsultaContexto {
    public record Objetivo(String titulo,BigDecimal alvo,BigDecimal guardado,LocalDate prazo) {}
    public record Categoria(String categoria,BigDecimal total) {}
    public record Contexto(FinanceiroService.Resumo atual,List<FinanceiroService.Resumo> ultimosMeses,
        List<Categoria> maioresCategoriasDoMes,List<Objetivo> metas,int totalMetas,int totalCategorias,String moeda) {}
    private final FinanceiroService financeiro;
    private final TransacaoRepository despesas;
    private final MetaRepository metas;
    private final UsuarioRepository usuarios;
    public ChatConsultaContexto(FinanceiroService financeiro,TransacaoRepository despesas,MetaRepository metas,UsuarioRepository usuarios){
        this.financeiro=financeiro;this.despesas=despesas;this.metas=metas;this.usuarios=usuarios;
    }
    @Transactional(readOnly=true)
    public Contexto obter(Long usuario){
        YearMonth mes=YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        FinanceiroService.Resumo atual=financeiro.resumo(usuario,mes.toString());
        List<FinanceiroService.Resumo> historico=new ArrayList<>();
        for(int i=1;i<=5;i++)historico.add(financeiro.resumo(usuario,mes.minusMonths(i).toString()));
        Map<String,BigDecimal> categorias=new HashMap<>();
        for(Transacao t:despesas.findByUsuarioIdAndDataGreaterThanEqualAndDataLessThanOrderByDataAscIdAsc(usuario,mes.atDay(1),mes.plusMonths(1).atDay(1)))categorias.merge(t.getCategoria(),t.getValor(),BigDecimal::add);
        List<Categoria> maiores=categorias.entrySet().stream().sorted(Map.Entry.<String,BigDecimal>comparingByValue().reversed())
            .limit(20).map(e->new Categoria(e.getKey(),e.getValue())).toList();
        List<MetaFinanceira> objetivos=metas.findByUsuarioIdOrderByPrazoAscIdAsc(usuario);
        return new Contexto(atual,historico,maiores,objetivos.stream().limit(100)
            .map(m->new Objetivo(m.getTitulo(),m.getValorAlvo(),m.getValorAtual(),m.getPrazo())).toList(),objetivos.size(),categorias.size(),
            usuarios.findById(usuario).map(Usuario::getMoeda).orElse("BRL"));
    }
}
