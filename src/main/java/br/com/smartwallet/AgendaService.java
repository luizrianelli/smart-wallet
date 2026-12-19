package br.com.smartwallet;

import java.math.BigDecimal;
import java.time.*;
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
        return criar(user,i,DespesaAgendada.Natureza.DESPESA);
    }

    private DespesaAgendada criar(Long user,AgendaController.Cadastro i,DespesaAgendada.Natureza natureza){
        if(i.primeiroVencimento().getYear()<1900||i.primeiroVencimento().getYear()>9998)throw erro("Confira o primeiro vencimento.");
        if(i.tipo()!=DespesaAgendada.Tipo.PARCELADA&&(i.parcelas()!=1||i.juros().signum()!=0))throw erro("Parcelas e juros se aplicam somente à compra parcelada.");
        if(i.tipo()==DespesaAgendada.Tipo.PARCELADA&&i.valor().add(i.juros()).compareTo(new BigDecimal(i.parcelas()).movePointLeft(2))<0)throw erro("Cada parcela precisa ter pelo menos R$ 0,01.");
        if(i.valor().add(i.juros()).compareTo(new BigDecimal("9999999999999.99"))>0)throw erro("O total ultrapassa o limite permitido.");
        if(i.primeiroVencimento().plusMonths(i.parcelas()-1L).getYear()>9998)throw erro("A última parcela ultrapassa o ano permitido.");
        return agendas.save(new DespesaAgendada(user,i.descricao(),i.categoria(),i.tipo(),natureza,
            i.valor(),i.juros(),i.primeiroVencimento(),i.parcelas()));
    }

    /** Ocorrência da conta no mês, ainda sem considerar pagamento; null se não houver. */
    static Conta ocorrencia(DespesaAgendada a,YearMonth mes){
        return a.ocorrenciaNoMes(mes).map(n->new Conta(a.getId(),a.getDescricao(),a.getCategoria(),a.getTipo(),
            a.vencimento(n),a.valorDaOcorrencia(n),n+1,a.getParcelas(),false,null,null,a.encerrada(),a.getNatureza(),null)).orElse(null);
    }

    @Transactional
    public DespesaAgendada criarReceita(Long user,AgendaController.ReceitaMensal i){
        return criar(user,new AgendaController.Cadastro(i.descricao(),i.categoria(),DespesaAgendada.Tipo.MENSAL,i.valor(),BigDecimal.ZERO,i.primeiroVencimento(),1),
            DespesaAgendada.Natureza.RECEITA);
    }

    @Transactional(readOnly=true)
    public List<Conta> listar(Long user,String mes){
        YearMonth m=WalletController.month(mes);
        List<Conta> result=new ArrayList<>();
        Map<Long,PagamentoAgendado> pagos=new HashMap<>();
        pagamentos.noMes(user,m.atDay(1),m.atEndOfMonth()).forEach(p->pagos.put(p.getAgendaId(),p));
        for(DespesaAgendada a:agendas.findByUsuarioIdOrderByIdAsc(user)){
            Conta c=ocorrencia(a,m);
            if(c==null)continue;
            PagamentoAgendado p=pagos.get(a.getId());
            if(p!=null){
                Lancamento l=a.isReceita()
                    ? receitas.findById(p.getReceitaId()).orElseThrow()
                    : transacoes.findById(p.getTransacaoId()).orElseThrow();
                c=new Conta(c.agendaId(),c.descricao(),c.categoria(),c.tipo(),c.vencimento(),l.getValor(),c.parcela(),c.parcelas(),
                    true,l.getData(),p.getTransacaoId(),c.encerrada(),a.getNatureza(),p.getReceitaId());
            }
            else if(a.canceladaEm(c.vencimento()))continue;
            result.add(c);
        }
        result.sort(Comparator.comparing(Conta::vencimento).thenComparing(Conta::agendaId));
        return result;
    }

    private DespesaAgendada obter(Long user,Long id){return agendas.bloquear(id,user).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Conta não encontrada."));}

    private Conta validar(DespesaAgendada a,LocalDate vencimento){
        if(vencimento.getYear()<1900||vencimento.getYear()>9998)throw erro("Confira o vencimento.");
        Conta c=ocorrencia(a,YearMonth.from(vencimento));
        if(c==null||!c.vencimento().equals(vencimento))throw erro("Este vencimento não pertence à conta.");
        return c;
    }

    @Transactional
    public void pagar(Long user,Long id,LocalDate vencimento,LocalDate data){
        DespesaAgendada a=obter(user,id);
        Conta c=validar(a,vencimento);
        if(pagamentos.findByAgendaIdAndVencimento(id,vencimento).isPresent())return;
        if(a.canceladaEm(vencimento))throw erro("Esta ocorrência foi cancelada.");
        if(data.isAfter(hoje())||data.getYear()<1900)throw erro("O pagamento precisa ter ocorrido até hoje.");
        Lancamento l=a.lancar(c.valor(),data);
        if(l instanceof Receita r) receitas.save(r);
        else transacoes.save((Transacao)l);
        pagamentos.save(new PagamentoAgendado(id,vencimento,l));
    }

    @Transactional
    public void desfazer(Long user,Long id,LocalDate vencimento){
        DespesaAgendada a=obter(user,id);
        validar(a,vencimento);
        pagamentos.findByAgendaIdAndVencimento(id,vencimento).ifPresent(p->{
            pagamentos.delete(p);
            pagamentos.flush();
            if(p.getReceitaId()!=null)receitas.deleteById(p.getReceitaId());
            else transacoes.deleteById(p.getTransacaoId());
        });
    }

    @Transactional
    public void encerrar(Long user,Long id,LocalDate desde){
        DespesaAgendada a=obter(user,id);
        validar(a,desde);
        a.encerrar(desde);
    }
}
