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
        return new Status(telegram.ativo(),u.telegramConectado(),telegram.usuarioDoBot());
    }

    @Transactional
    public Codigo gerarCodigo(Long usuario) {
        Usuario u=usuarios.findById(usuario).orElseThrow();
        StringBuilder c=new StringBuilder();
        for(int i=0;i<8;i++) c.append(ALFABETO.charAt(aleatorio.nextInt(ALFABETO.length())));
        u.gerarCodigoTelegram(c.toString(),Instant.now().plus(VALIDADE_CODIGO));
        usuarios.save(u);
        String bot=telegram.usuarioDoBot();
        return new Codigo(u.getTelegramCodigo(),bot==null?null:"https://t.me/"+bot+"?start="+u.getTelegramCodigo(),u.getTelegramCodigoExpira());
    }

    @Transactional
    public void desconectar(Long usuario) {
        Usuario u=usuarios.findById(usuario).orElseThrow();
        if(u.telegramConectado()) {
            ultimos.remove(u.getTelegramChatId());
            telegram.enviar(u.getTelegramChatId(),"Este chat foi desligado da sua conta do Smart Wallet.");
        }
        u.desconectarTelegram();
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
            case "/desconectar" -> desconectar(u.getId());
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
        if(alvo.isEmpty() || !alvo.get().codigoTelegramValido(Instant.now())) {
            telegram.enviar(chatId,"Código inválido ou expirado. Gere um novo em Segurança da conta > Conectar Telegram.");
            return;
        }
        usuarios.findByTelegramChatId(chatId).ifPresent(antigo->{ antigo.desconectarTelegram(); usuarios.saveAndFlush(antigo); });
        Usuario u=alvo.get();
        u.conectarTelegram(chatId);
        usuarios.save(u);
        log.info("Telegram conectado; usuario={}",u.getId());
        telegram.enviar(chatId,"Pronto, "+primeiroNome(u.getNome())+"! Este chat está ligado ao seu Smart Wallet.\n\n"+ajuda());
    }

    static String ajuda() {
        return "Escreva o que gastou ou recebeu, do seu jeito:\n"
            +"• gastei 30 com cinema\n• uber 18,50\n• mercado 230 ontem\n• recebi 1500 de salário\n\n"
            +"Comandos:\n/saldo resumo do mês\n/desfazer apaga o último registro feito aqui\n/desconectar desliga este chat da conta";
    }

    private void saldo(long chatId,Usuario u) {
        FinanceiroService.Resumo r=financeiro.resumo(u.getId(),YearMonth.now(FUSO).toString());
        telegram.enviar(chatId,"Resumo de "+YearMonth.now(FUSO).format(DateTimeFormatter.ofPattern("MM/yyyy"))+"\n"
            +"Receitas: "+dinheiro(r.receitas(),u.getMoeda())+"\nDespesas: "+dinheiro(r.despesas(),u.getMoeda())+"\nSaldo disponível: "+dinheiro(r.saldoDisponivel(),u.getMoeda()));
    }

    private void desfazer(long chatId,Usuario u) {
        Registro ultimo=ultimos.remove(chatId);
        if(ultimo==null) { telegram.enviar(chatId,"Não há registro recente feito por aqui para desfazer."); return; }
        boolean apagou;
        if(ultimo.receita()) apagou=receitas.findByIdAndUsuarioId(ultimo.id(),u.getId()).map(r->{receitas.delete(r);return true;}).orElse(false);
        else apagou=transacoes.findByIdAndUsuarioId(ultimo.id(),u.getId()).map(t->{transacoes.delete(t);return true;}).orElse(false);
        telegram.enviar(chatId,apagou?"Último registro apagado.":"Esse registro já tinha sido apagado no app.");
    }

    private void registrar(long chatId,Usuario u,String texto) {
        LocalDate hoje=LocalDate.now(FUSO);
        GeminiClient.Lancamento l=null;
        if(limitador.permitir("ia:"+u.getId(),30,Duration.ofHours(1))) {
            try {
                List<String> cats=new ArrayList<>(CATEGORIAS_DESPESA);
                for(String c:transacoes.categoriasDesde(u.getId(),hoje.minusDays(90))) if(cats.size()<25 && cats.stream().noneMatch(x->x.equalsIgnoreCase(c))) cats.add(c);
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
            Receita r=new Receita(u.getId());
            r.atualizar(valor,data,descricao,categoria);
            id=receitas.save(r).getId();
        } else {
            Transacao t=new Transacao(u.getId());
            t.atualizar(valor,data,descricao,categoria);
            id=transacoes.save(t).getId();
        }
        ultimos.put(chatId,new Registro(receita,id));
        telegram.enviar(chatId,(receita?"Receita registrada":"Despesa registrada")+"\n"
            +descricao+(descricao.equalsIgnoreCase(categoria)?"":" · "+categoria)+"\n"
            +dinheiro(valor,u.getMoeda())+" · "+data.format(DATA_BR)+"\n\nSe estiver errado, envie /desfazer.");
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

        private static final List<String> MESES=List.of("jan","fev","mar","abr","mai","jun","jul","ago","set","out","nov","dez");
        private static final String MES="(jan(?:eiro)?|fev(?:ereiro)?|mar(?:co)?|abr(?:il)?|maio?|jun(?:ho)?|jul(?:ho)?|ago(?:sto)?|set(?:embro)?|out(?:ubro)?|nov(?:embro)?|dez(?:embro)?)";
        private static final String ANO="(?:(?:\\s+de\\s+|\\s+|/)(20\\d{2}))?";
        /** "22 de dezembro", "dia 22 dez 2026" | "22/12", "22/12/2026" | "dia 22". */
        private static final List<Pattern> DATAS=List.of(
            Pattern.compile("(?:\\b(?:no\\s+)?dia\\s+)?(?<![\\d,.])\\b(\\d{1,2})\\s+(?:de\\s+)?"+MES+"\\b"+ANO),
            Pattern.compile("(?:\\b(?:no\\s+)?dia\\s+)?(?<![\\d,./])(\\d{1,2})/(\\d{1,2})(?:/(20\\d{2}|\\d{2}))?(?![\\d/])"),
            Pattern.compile("\\b(?:no\\s+)?dia\\s+(\\d{1,2})(?![\\d/]|[.,]\\d)"));
        /** Valor com indicação clara de dinheiro: "R$ 160", "160 reais", "valor 160", "12,50". */
        private static final Pattern VALOR_MARCADO=Pattern.compile("(?:r\\$|\\bvalor(?:\\s+de)?)\\s*"+VALOR.pattern()+"|"+VALOR.pattern()+"\\s*(?:reais|real)\\b|(?<![\\d.,])(\\d[\\d.]*,\\d{2})(?!\\d)");

        record Trecho(LocalDate data,int inicio,int fim) {}

        /** Data escrita na mensagem; sem mês ou ano, usa a ocorrência mais recente que não esteja no futuro. */
        static Trecho data(String base,LocalDate hoje) {
            for(int i=0;i<DATAS.size();i++) {
                Matcher m=DATAS.get(i).matcher(base);
                while(m.find()) {
                    int dia=Integer.parseInt(m.group(1));
                    LocalDate d=null;
                    if(i==2) {
                        for(int k=0;k<3 && d==null;k++) {
                            LocalDate c=montar(YearMonth.from(hoje).minusMonths(k),dia);
                            if(c!=null && !c.isAfter(hoje)) d=c;
                        }
                    } else {
                        int mes=i==0?MESES.indexOf(m.group(2).substring(0,3))+1:Integer.parseInt(m.group(2));
                        if(mes<1 || mes>12) continue;
                        if(m.group(3)!=null) {
                            int ano=Integer.parseInt(m.group(3));
                            d=montar(YearMonth.of(ano<100?2000+ano:ano,mes),dia);
                        } else {
                            d=montar(YearMonth.of(hoje.getYear(),mes),dia);
                            if(d!=null && d.isAfter(hoje)) d=montar(YearMonth.of(hoje.getYear()-1,mes),dia);
                        }
                    }
                    if(d!=null) return new Trecho(d,m.start(),m.end());
                }
            }
            return null;
        }
        private static LocalDate montar(YearMonth mes,int dia) { return mes.isValidDay(dia)?mes.atDay(dia):null; }

        static GeminiClient.Lancamento ler(String texto) { return ler(texto,LocalDate.now(FUSO)); }

        static GeminiClient.Lancamento ler(String original,LocalDate hoje) {
            String texto=Normalizer.normalize(original,Normalizer.Form.NFC);
            Trecho dataEscrita=data(semAcento(texto),hoje);
            // A data sai do texto antes de procurar o valor, para "dia 22" não virar R$ 22.
            if(dataEscrita!=null) texto=texto.substring(0,dataEscrita.inicio())+" "+texto.substring(dataEscrita.fim());
            else texto=texto.replaceAll("(?i)\\bdia\\s+\\d+(?![\\d/]|[.,]\\d)"," "); // dia que não existe (ex.: 45) também não é valor
            String base=semAcento(texto);
            Matcher marcado=VALOR_MARCADO.matcher(base);
            Matcher m=VALOR.matcher(base);
            boolean achou=marcado.find()?m.find(marcado.start(marcado.group(1)!=null?1:marcado.group(2)!=null?2:3)):m.find();
            if(!achou) return new GeminiClient.Lancamento("NENHUM",null,null,null,null);
            String bruto=m.group(1);
            String normal=bruto.contains(",")?bruto.replace(".","").replace(",","."):(bruto.matches("\\d{1,3}(\\.\\d{3})+")?bruto.replace(".",""):bruto);
            BigDecimal valor;
            try { valor=new BigDecimal(normal); } catch(NumberFormatException e) { return new GeminiClient.Lancamento("NENHUM",null,null,null,null); }
            boolean receita=RECEITA.matcher(base).find();
            String resto=(texto.substring(0,m.start())+" "+texto.substring(m.end()))
                .replaceAll("(?i)(r\\$|us\\$|€|\\$)|\\b(reais|real|euros?|dolares|dólares|dolar|dólar|gastei|valor|paguei|comprei|recebi|ganhei|entrou|hoje|ontem|anteontem)\\b"," ")
                .replaceAll("(?i)^\\s*(com|no|na|em|de|do|da|pro|pra|para|o|a)\\s+"," ")
                .replaceAll("\\s+"," ").trim();
            resto=resto.replaceAll("(?i)^(com|no|na|em|de|do|da|pro|pra|para)\\s+","").trim();
            String categoria=null;
            String restoBase=semAcento(resto);
            for(var e:PALAVRAS.entrySet()) if(Pattern.compile("\\b"+Pattern.quote(e.getKey())+"\\b").matcher(restoBase+" "+base).find()) { categoria=e.getValue(); break; }
            if(categoria==null) categoria=receita?"Outras receitas":"Outros";
            if(receita && (categoria.equals("Salário")||categoria.equals("Bônus"))) {} else if(receita) categoria="Outras receitas";
            String descricao=resto.isBlank()?categoria:resto;
            LocalDate data=dataEscrita!=null?dataEscrita.data():base.contains("anteontem")?hoje.minusDays(2):base.contains("ontem")?hoje.minusDays(1):hoje;
            return new GeminiClient.Lancamento(receita?"RECEITA":"DESPESA",valor,descricao,categoria,data.toString());
        }
    }
}
