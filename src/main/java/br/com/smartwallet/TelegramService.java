package br.com.smartwallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bot do Telegram: liga o chat à conta com um código de uso único e transforma frases como
 * "gastei 30 com cinema" em despesas (ou receitas) da conta ligada.
 */
@Service
public class TelegramService {
    private static final Logger log=LoggerFactory.getLogger(TelegramService.class);
    static final ZoneId FUSO=ZoneId.of("America/Sao_Paulo");
    static final Duration VALIDADE_CODIGO=Duration.ofMinutes(15);
    static final BigDecimal MAXIMO=new BigDecimal("9999999999999.99");
    static final List<String> CATEGORIAS_DESPESA=List.of("Academia","Assinatura","Lazer","Mercado","Comida","Uber","Dívida");
    static final List<String> CATEGORIAS_RECEITA=List.of("Salário","Bônus");
    private static final String ALFABETO="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final DateTimeFormatter DATA_BR=DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TelegramClient telegram;
    private final UsuarioRepository usuarios;
    private final TransacaoRepository transacoes;
    private final ReceitaRepository receitas;
    private final FinanceiroService financeiro;
    private final GeminiClient gemini;
    private final LimitadorTentativas limitador;
    private final SecureRandom aleatorio=new SecureRandom();
    /** Último registro feito por cada chat, para o /desfazer. */
    private final Map<Long,Registro> ultimos=new ConcurrentHashMap<>();
    record Registro(boolean receita,Long id) {}

    public TelegramService(TelegramClient telegram,UsuarioRepository usuarios,TransacaoRepository transacoes,ReceitaRepository receitas,
            FinanceiroService financeiro,GeminiClient gemini,LimitadorTentativas limitador) {
        this.telegram=telegram;this.usuarios=usuarios;this.transacoes=transacoes;this.receitas=receitas;
        this.financeiro=financeiro;this.gemini=gemini;this.limitador=limitador;
    }

    // ---------- Conexão pela conta ----------

    public record Status(boolean disponivel,boolean conectado,String bot) {}
    public record Codigo(String codigo,String link,Instant expiraEm) {}

    public Status status(Long usuario) {
        Usuario u=usuarios.findById(usuario).orElseThrow();
        return new Status(telegram.ativo(),u.telegramChatId!=null,telegram.usuarioDoBot());
    }

    @Transactional
    public Codigo gerarCodigo(Long usuario) {
        Usuario u=usuarios.findById(usuario).orElseThrow();
        StringBuilder c=new StringBuilder();
        for(int i=0;i<8;i++) c.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        u.telegramCodigo=c.toString();
        u.telegramCodigoExpira=Instant.now().plus(VALIDADE_CODIGO);
        usuarios.save(u);
        String bot=telegram.usuarioDoBot();
        return new Codigo(u.telegramCodigo,bot==null?null:"https://t.me/"+bot+"?start="+u.telegramCodigo,u.telegramCodigoExpira);
    }

    @Transactional
    public void desconectar(Long usuario) {
        Usuario u=usuarios.findById(usuario).orElseThrow();
        if(u.telegramChatId!=null) { ultimos.remove(u.telegramChatId); telegram.enviar(u.telegramChatId,"Este chat foi desligado da sua conta do Smart Wallet."); }
        u.telegramChatId=null;u.telegramCodigo=null;u.telegramCodigoExpira=null;
        usuarios.save(u);
    }

    // ---------- Mensagens recebidas ----------

    @Transactional
    public void receber(long chatId,String textoBruto) {
        String texto=textoBruto==null?"":textoBruto.trim();
        if(texto.length()>500) texto=texto.substring(0,500);
        if(!limitador.permitir("telegram:"+chatId,60,Duration.ofHours(1))) {
            telegram.enviar(chatId,"Muitas mensagens em pouco tempo. Tente de novo daqui a pouco.");
            return;
        }
        String comando=texto.startsWith("/")?texto.split("\\s+")[0].toLowerCase(Locale.ROOT).replaceAll("@.*$",""):"";
        if(comando.equals("/start")) { iniciar(chatId,texto); return; }
        Optional<Usuario> dono=usuarios.findByTelegramChatId(chatId);
        if(dono.isEmpty()) {
            telegram.enviar(chatId,"Este chat ainda não está ligado a uma conta.\n\nNo Smart Wallet, abra o menu, entre em Segurança da conta e toque em Conectar Telegram.");
            return;
        }
        Usuario u=dono.get();
        switch(comando) {
            case "/ajuda","/help" -> telegram.enviar(chatId,ajuda());
            case "/saldo" -> saldo(chatId,u);
            case "/desfazer" -> desfazer(chatId,u);
            case "/desconectar" -> { desconectar(u.id); }
            case "" -> registrar(chatId,u,texto);
            default -> telegram.enviar(chatId,"Comando não reconhecido.\n\n"+ajuda());
        }
    }

    private void iniciar(long chatId,String texto) {
        String[] partes=texto.split("\\s+");
        if(partes.length<2) {
            boolean ligado=usuarios.findByTelegramChatId(chatId).isPresent();
            telegram.enviar(chatId,ligado?"Este chat já está ligado à sua conta.\n\n"+ajuda()
                :"Olá! Para começar, ligue este chat à sua conta: no Smart Wallet, abra o menu, entre em Segurança da conta e toque em Conectar Telegram.");
            return;
        }
        String codigo=partes[1].trim().toUpperCase(Locale.ROOT);
        Optional<Usuario> alvo=codigo.matches("[A-Z0-9]{8}")?usuarios.findByTelegramCodigo(codigo):Optional.empty();
        if(alvo.isEmpty() || alvo.get().telegramCodigoExpira==null || alvo.get().telegramCodigoExpira.isBefore(Instant.now())) {
            telegram.enviar(chatId,"Código inválido ou expirado. Gere um novo em Segurança da conta > Conectar Telegram.");
            return;
        }
        usuarios.findByTelegramChatId(chatId).ifPresent(antigo->{ antigo.telegramChatId=null; usuarios.saveAndFlush(antigo); });
        Usuario u=alvo.get();
        u.telegramChatId=chatId;u.telegramCodigo=null;u.telegramCodigoExpira=null;
        usuarios.save(u);
        log.info("Telegram conectado; usuario={}",u.id);
        telegram.enviar(chatId,"Pronto, "+primeiroNome(u.nome)+"! Este chat está ligado ao seu Smart Wallet.\n\n"+ajuda());
    }

    static String ajuda() {
        return "Escreva o que gastou ou recebeu, do seu jeito:\n"
            +"• gastei 30 com cinema\n• uber 18,50\n• mercado 230 ontem\n• recebi 1500 de salário\n\n"
            +"Comandos:\n/saldo resumo do mês\n/desfazer apaga o último registro feito aqui\n/desconectar desliga este chat da conta";
    }

    private void saldo(long chatId,Usuario u) {
        FinanceiroService.Resumo r=financeiro.resumo(u.id,YearMonth.now(FUSO).toString());
        telegram.enviar(chatId,"Resumo de "+YearMonth.now(FUSO).format(DateTimeFormatter.ofPattern("MM/yyyy"))+"\n"
            +"Receitas: "+dinheiro(r.receitas(),u.moeda)+"\nDespesas: "+dinheiro(r.despesas(),u.moeda)+"\nSaldo disponível: "+dinheiro(r.saldoDisponivel(),u.moeda));
    }

    private void desfazer(long chatId,Usuario u) {
        Registro ultimo=ultimos.remove(chatId);
        if(ultimo==null) { telegram.enviar(chatId,"Não há registro recente feito por aqui para desfazer."); return; }
        boolean apagou;
        if(ultimo.receita()) apagou=receitas.findByIdAndUsuarioId(ultimo.id(),u.id).map(r->{receitas.delete(r);return true;}).orElse(false);
        else apagou=transacoes.findByIdAndUsuarioId(ultimo.id(),u.id).map(t->{transacoes.delete(t);return true;}).orElse(false);
        telegram.enviar(chatId,apagou?"Último registro apagado.":"Esse registro já tinha sido apagado no app.");
    }

    private void registrar(long chatId,Usuario u,String texto) {
        LocalDate hoje=LocalDate.now(FUSO);
        GeminiClient.Lancamento l=null;
        if(limitador.permitir("ia:"+u.id,30,Duration.ofHours(1))) {
            try {
                List<String> cats=new ArrayList<>(CATEGORIAS_DESPESA);
                for(String c:transacoes.categoriasDesde(u.id,hoje.minusDays(90))) if(cats.size()<25 && cats.stream().noneMatch(x->x.equalsIgnoreCase(c))) cats.add(c);
                cats.addAll(CATEGORIAS_RECEITA);
                l=gemini.interpretarLancamento(texto,hoje,cats);
            } catch(Exception e) { log.info("Telegram: IA indisponível, usando leitura simples; tipo={}",e.getClass().getSimpleName()); }
        }
        if(l==null || l.tipo()==null) l=InterpretadorSimples.ler(texto);
        if(l==null || "NENHUM".equals(l.tipo())) {
            telegram.enviar(chatId,"Não encontrei um valor nessa mensagem.\n\n"+ajuda());
            return;
        }
        BigDecimal valor=l.valor()==null?null:l.valor().setScale(2,RoundingMode.HALF_UP);
        if(valor==null || valor.signum()<=0 || valor.compareTo(MAXIMO)>0) { telegram.enviar(chatId,"O valor precisa ser maior que zero."); return; }
        LocalDate data=hoje;
        try { if(l.data()!=null && !l.data().isBlank()) data=LocalDate.parse(l.data().trim()); } catch(Exception ignorada) { data=hoje; }
        if(data.isAfter(hoje) || data.isBefore(hoje.minusYears(5))) data=hoje;
        boolean receita="RECEITA".equals(l.tipo());
        String categoria=limpar(l.categoria(),60,receita?"Outras receitas":"Outros");
        String descricao=limpar(l.descricao(),250,categoria);
        Long id;
        if(receita) {
            Receita r=new Receita();r.usuarioId=u.id;r.valor=valor;r.data=data;r.descricao=descricao;r.categoria=categoria;
            id=receitas.save(r).id;
        } else {
            Transacao t=new Transacao();t.usuarioId=u.id;t.valor=valor;t.data=data;t.descricao=descricao;t.categoria=categoria;
            id=transacoes.save(t).id;
        }
        ultimos.put(chatId,new Registro(receita,id));
        telegram.enviar(chatId,(receita?"Receita registrada":"Despesa registrada")+"\n"
            +descricao+(descricao.equalsIgnoreCase(categoria)?"":" · "+categoria)+"\n"
            +dinheiro(valor,u.moeda)+" · "+data.format(DATA_BR)+"\n\nSe estiver errado, envie /desfazer.");
    }

    static String limpar(String s,int max,String padrao) {
        if(s==null) return padrao;
        String v=s.replaceAll("[\\p{Cntrl}]"," ").replaceAll("\\s+"," ").trim();
        if(v.isEmpty()) return padrao;
        v=v.substring(0,1).toUpperCase(new Locale("pt","BR"))+v.substring(1);
        return v.length()>max?v.substring(0,max):v;
    }
    static String dinheiro(BigDecimal v) { return dinheiro(v,"BRL"); }
    static String dinheiro(BigDecimal v,String moeda) {
        NumberFormat f=NumberFormat.getCurrencyInstance(new Locale("pt","BR"));
        f.setCurrency(Currency.getInstance(moeda==null?"BRL":moeda));
        return f.format(v==null?BigDecimal.ZERO:v).replace('\u00a0',' ');
    }
    static String primeiroNome(String nome) { return nome==null||nome.isBlank()?"tudo certo":nome.trim().split("\\s+")[0]; }

    /** Leitura sem IA para frases simples: valor + descrição, com palavras-chave para categoria. */
    static final class InterpretadorSimples {
        private static final Pattern VALOR=Pattern.compile("(?<![\\d,.])(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)(?![\\d])");
        private static final Pattern RECEITA=Pattern.compile("\\b(recebi|ganhei|entrou|entrada|salario|bonus|pix recebido|caiu)\\b");
        private static final Map<String,String> PALAVRAS=new LinkedHashMap<>();
        static {
            for(String p:List.of("uber","taxi","corrida")) PALAVRAS.put(p,"Uber");
            for(String p:List.of("cinema","show","bar","festa","jogo","passeio","viagem","lazer")) PALAVRAS.put(p,"Lazer");
            for(String p:List.of("mercado","supermercado","feira","hortifruti")) PALAVRAS.put(p,"Mercado");
            for(String p:List.of("ifood","lanche","restaurante","almoco","jantar","pizza","comida","padaria","cafe","hamburguer")) PALAVRAS.put(p,"Comida");
            for(String p:List.of("academia","gym","crossfit")) PALAVRAS.put(p,"Academia");
            for(String p:List.of("netflix","spotify","assinatura","prime","disney","youtube","psplus","icloud","claude","chatgpt")) PALAVRAS.put(p,"Assinatura");
            for(String p:List.of("divida","emprestimo","parcela","fatura","cartao")) PALAVRAS.put(p,"Dívida");
            PALAVRAS.put("salario","Salário");PALAVRAS.put("bonus","Bônus");
        }
        static String semAcento(String s) { return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT); }

        static GeminiClient.Lancamento ler(String texto) {
            String base=semAcento(texto);
            Matcher m=VALOR.matcher(base);
            if(!m.find()) return new GeminiClient.Lancamento("NENHUM",null,null,null,null);
            String bruto=m.group(1);
            String normal=bruto.contains(",")?bruto.replace(".","").replace(",","."):(bruto.matches("\\d{1,3}(\\.\\d{3})+")?bruto.replace(".",""):bruto);
            BigDecimal valor;
            try { valor=new BigDecimal(normal); } catch(NumberFormatException e) { return new GeminiClient.Lancamento("NENHUM",null,null,null,null); }
            boolean receita=RECEITA.matcher(base).find();
            String resto=(texto.substring(0,m.start())+" "+texto.substring(m.end()))
                .replaceAll("(?i)(r\\$|us\\$|€|\\$)|\\b(reais|real|euros?|dolares|dólares|dolar|dólar|gastei|paguei|comprei|recebi|ganhei|entrou|hoje|ontem|anteontem)\\b"," ")
                .replaceAll("(?i)^\\s*(com|no|na|em|de|do|da|pro|pra|para|o|a)\\s+"," ")
                .replaceAll("\\s+"," ").trim();
            resto=resto.replaceAll("(?i)^(com|no|na|em|de|do|da|pro|pra|para)\\s+","").trim();
            String categoria=null;
            String restoBase=semAcento(resto);
            for(var e:PALAVRAS.entrySet()) if(Pattern.compile("\\b"+Pattern.quote(e.getKey())+"\\b").matcher(restoBase+" "+base).find()) { categoria=e.getValue(); break; }
            if(categoria==null) categoria=receita?"Outras receitas":"Outros";
            if(receita && (categoria.equals("Salário")||categoria.equals("Bônus"))) {} else if(receita) categoria="Outras receitas";
            String descricao=resto.isBlank()?categoria:resto;
            LocalDate hoje=LocalDate.now(FUSO);
            LocalDate data=base.contains("anteontem")?hoje.minusDays(2):base.contains("ontem")?hoje.minusDays(1):hoje;
            return new GeminiClient.Lancamento(receita?"RECEITA":"DESPESA",valor,descricao,categoria,data.toString());
        }
    }
}
