package br.com.smartwallet;

import java.math.BigDecimal;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FinanceiroService {
    public record Resumo(String mes,BigDecimal saldoInicial,BigDecimal saldoAbertura,
        BigDecimal receitas,BigDecimal despesas,BigDecimal saldoDisponivel) {}
    private final UsuarioRepository usuarios;
    private final TransacaoRepository despesas;
    private final ReceitaRepository receitas;
    public FinanceiroService(UsuarioRepository usuarios,TransacaoRepository despesas,ReceitaRepository receitas) {
        this.usuarios=usuarios;this.despesas=despesas;this.receitas=receitas;
    }
    @Transactional(readOnly=true)
    public Resumo resumo(Long usuario,String mes) {
        YearMonth m=WalletController.month(mes);
        BigDecimal inicial=obterUsuario(usuario).getSaldoInicial();
        BigDecimal entradasAntes=receitas.totalAntesDe(usuario,m.atDay(1));
        BigDecimal saidasAntes=despesas.totalAntesDe(usuario,m.atDay(1));
        BigDecimal entradas=receitas.totalAntesDe(usuario,m.plusMonths(1).atDay(1)).subtract(entradasAntes);
        BigDecimal saidas=despesas.totalAntesDe(usuario,m.plusMonths(1).atDay(1)).subtract(saidasAntes);
        BigDecimal abertura=inicial.add(entradasAntes).subtract(saidasAntes);
        return new Resumo(mes,inicial,abertura,entradas,saidas,abertura.add(entradas).subtract(saidas));
    }
    @Transactional
    public Dtos.SaldoInicial definirSaldo(Long usuario,Dtos.SaldoInicial input) {
        Usuario u=obterUsuario(usuario);
        u.definirSaldoInicial(input.valor());
        usuarios.save(u);
        return new Dtos.SaldoInicial(u.getSaldoInicial());
    }
    private Usuario obterUsuario(Long id) {
        return usuarios.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Usuário não encontrado. Entre novamente."));
    }
}
