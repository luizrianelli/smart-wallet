package br.com.smartwallet;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AgendaService {
    public record Conta(Long agendaId,String descricao,String categoria,DespesaAgendada.Tipo tipo,
        LocalDate vencimento,BigDecimal valor,int parcela,int parcelas,boolean paga,LocalDate pagaEm,Long transacaoId,boolean encerrada,DespesaAgendada.Natureza natureza,Long receitaId) {}
    private final AgendaRepository agendas;
    private final PagamentoRepository pagamentos;
    private final TransacaoRepository transacoes;
    private final ReceitaRepository receitas;
    public AgendaService(AgendaRepository a,PagamentoRepository p,TransacaoRepository t,ReceitaRepository r){agendas=a;pagamentos=p;transacoes=t;receitas=r;}
    static LocalDate hoje(){return LocalDate.now(ZoneId.of("America/Sao_Paulo"));}
    static ResponseStatusException erro(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
    @Transactional
    public DespesaAgendada criar(Long user,AgendaController.Cadastro i){
        if(i.primeiroVencimento().getYear()<1900||i.primeiroVencimento().getYear()>9998)throw erro("Confira o primeiro vencimento.");
        if(i.tipo()!=DespesaAgendada.Tipo.PARCELADA&&(i.parcelas()!=1||i.juros().signum()!=0))throw erro("Parcelas e juros se aplicam somente à compra parcelada.");
        if(i.tipo()==DespesaAgendada.Tipo.PARCELADA&&i.valor().add(i.juros()).compareTo(new BigDecimal(i.parcelas()).movePointLeft(2))<0)throw erro("Cada parcela precisa ter pelo menos R$ 0,01.");
        if(i.valor().add(i.juros()).compareTo(new BigDecimal("9999999999999.99"))>0)throw erro("O total ultrapassa o limite permitido.");
        if(i.primeiroVencimento().plusMonths(i.parcelas()-1L).getYear()>9998)throw erro("A última parcela ultrapassa o ano permitido.");
        DespesaAgendada a=new DespesaAgendada();a.usuarioId=user;a.descricao=i.descricao().trim();a.categoria=i.categoria().trim();a.tipo=i.tipo();a.valor=i.valor();a.juros=i.juros();a.parcelas=i.parcelas();a.primeiroVencimento=i.primeiroVencimento();return agendas.save(a);
    }
    static Conta ocorrencia(DespesaAgendada a,YearMonth mes){
        long n=ChronoUnit.MONTHS.between(YearMonth.from(a.primeiroVencimento),mes);
        if(n<0||(a.tipo!=DespesaAgendada.Tipo.MENSAL&&n>=a.parcelas))return null;
        LocalDate dia=a.primeiroVencimento.plusMonths(n);
        BigDecimal total=a.valor.add(a.juros),valor=total;
        if(a.tipo==DespesaAgendada.Tipo.PARCELADA){BigDecimal base=total.divide(BigDecimal.valueOf(a.parcelas),2,RoundingMode.DOWN);valor=n==a.parcelas-1?total.subtract(base.multiply(BigDecimal.valueOf(a.parcelas-1))):base;}
        return new Conta(a.id,a.descricao,a.categoria,a.tipo,dia,valor,(int)n+1,a.parcelas,false,null,null,a.encerradaEm!=null,a.natureza,null);
    }
    @Transactional
    public DespesaAgendada criarReceita(Long user,AgendaController.ReceitaMensal i){
        DespesaAgendada a=criar(user,new AgendaController.Cadastro(i.descricao(),i.categoria(),DespesaAgendada.Tipo.MENSAL,i.valor(),BigDecimal.ZERO,i.primeiroVencimento(),1));a.natureza=DespesaAgendada.Natureza.RECEITA;return a;
    }
    @Transactional(readOnly=true)
    public List<Conta> listar(Long user,String mes){
        YearMonth m=WalletController.month(mes);List<Conta> result=new ArrayList<>();
        Map<Long,PagamentoAgendado> pagos=new HashMap<>();pagamentos.noMes(user,m.atDay(1),m.atEndOfMonth()).forEach(p->pagos.put(p.agendaId,p));
        for(DespesaAgendada a:agendas.findByUsuarioIdOrderByIdAsc(user)){
            Conta c=ocorrencia(a,m);if(c==null)continue;PagamentoAgendado p=pagos.get(a.id);
            if(p!=null){
                BigDecimal valor;LocalDate data;
                if(a.natureza==DespesaAgendada.Natureza.RECEITA){Receita r=receitas.findById(p.receitaId).orElseThrow();valor=r.valor;data=r.data;}
                else{Transacao t=transacoes.findById(p.transacaoId).orElseThrow();valor=t.valor;data=t.data;}
                c=new Conta(c.agendaId(),c.descricao(),c.categoria(),c.tipo(),c.vencimento(),valor,c.parcela(),c.parcelas(),true,data,p.transacaoId,c.encerrada(),a.natureza,p.receitaId);
            }
            else if(a.encerradaEm!=null&&!c.vencimento().isBefore(a.encerradaEm))continue;
            result.add(c);
        }
        result.sort(Comparator.comparing(Conta::vencimento).thenComparing(Conta::agendaId));return result;
    }
    private DespesaAgendada obter(Long user,Long id){return agendas.bloquear(id,user).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Conta não encontrada."));}
    private Conta validar(DespesaAgendada a,LocalDate vencimento){
        if(vencimento.getYear()<1900||vencimento.getYear()>9998)throw erro("Confira o vencimento.");
        Conta c=ocorrencia(a,YearMonth.from(vencimento));
        if(c==null||!c.vencimento().equals(vencimento))throw erro("Este vencimento não pertence à conta.");return c;
    }
    @Transactional
    public void pagar(Long user,Long id,LocalDate vencimento,LocalDate data){
        DespesaAgendada a=obter(user,id);Conta c=validar(a,vencimento);
        if(pagamentos.findByAgendaIdAndVencimento(id,vencimento).isPresent())return;
        if(a.encerradaEm!=null&&!vencimento.isBefore(a.encerradaEm))throw erro("Esta ocorrência foi cancelada.");
        if(data.isAfter(hoje())||data.getYear()<1900)throw erro("O pagamento precisa ter ocorrido até hoje.");
        PagamentoAgendado p=new PagamentoAgendado();p.agendaId=id;p.vencimento=vencimento;
        if(a.natureza==DespesaAgendada.Natureza.RECEITA){Receita r=new Receita();r.usuarioId=user;r.valor=c.valor();r.data=data;r.descricao=a.descricao;r.categoria=a.categoria;receitas.save(r);p.receitaId=r.id;}
        else{Transacao t=new Transacao();t.usuarioId=user;t.valor=c.valor();t.data=data;t.descricao=a.descricao;t.categoria=a.categoria;transacoes.save(t);p.transacaoId=t.id;}
        pagamentos.save(p);
    }
    @Transactional
    public void desfazer(Long user,Long id,LocalDate vencimento){
        DespesaAgendada a=obter(user,id);validar(a,vencimento);
        pagamentos.findByAgendaIdAndVencimento(id,vencimento).ifPresent(p->{pagamentos.delete(p);pagamentos.flush();if(p.receitaId!=null)receitas.deleteById(p.receitaId);else transacoes.deleteById(p.transacaoId);});
    }
    @Transactional
    public void encerrar(Long user,Long id,LocalDate desde){
        DespesaAgendada a=obter(user,id);validar(a,desde);
        if(a.encerradaEm==null||desde.isBefore(a.encerradaEm))a.encerradaEm=desde;
    }
}
