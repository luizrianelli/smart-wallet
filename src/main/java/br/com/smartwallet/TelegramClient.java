package br.com.smartwallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Fala com a API de bots do Telegram: envia mensagens e registra o webhook ao iniciar.
 * Sem TELEGRAM_BOT_TOKEN a integração fica desligada.
 */
@Component
public class TelegramClient {
    private static final Logger log=LoggerFactory.getLogger(TelegramClient.class);
    private final String token,urlPublica,segredo;
    private final ObjectMapper mapper;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile String usuarioDoBot;

    public TelegramClient(@Value("${app.telegram.token:}") String token,@Value("${app.telegram.url-publica:}") String urlPublica,
            @Value("${app.jwt-secret}") String jwtSecret,ObjectMapper mapper) {
        this.token=token==null?"":token.trim();
        this.urlPublica=urlPublica==null?"":urlPublica.trim().replaceAll("/+$","");
        this.mapper=mapper;
        this.segredo=derivarSegredo(jwtSecret,this.token);
    }

    public boolean ativo() { return !token.isBlank(); }

    /** Segredo que o Telegram devolve no cabeçalho X-Telegram-Bot-Api-Secret-Token de cada chamada ao webhook. */
    static String derivarSegredo(String chave,String token) {
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(chave.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(("telegram-webhook:"+token).getBytes(StandardCharsets.UTF_8))).substring(0,48);
        } catch(Exception e) { throw new IllegalStateException(e); }
    }

    public boolean segredoConfere(String recebido) {
        return ativo() && recebido!=null && MessageDigest.isEqual(segredo.getBytes(StandardCharsets.UTF_8),recebido.getBytes(StandardCharsets.UTF_8));
    }

    /** Nome de usuário do bot (ex.: SmartWalletBot), usado no link de conexão. */
    public String usuarioDoBot() {
        if(!ativo()) return null;
        if(usuarioDoBot==null) {
            try { usuarioDoBot=chamar("getMe",Map.of()).path("result").path("username").asText(null); }
            catch(Exception e) { log.warn("Não foi possível consultar o bot do Telegram; tipo={}",e.getClass().getSimpleName()); }
        }
        return usuarioDoBot;
    }

    public void enviar(long chatId,String texto) {
        if(!ativo()) return;
        try { chamar("sendMessage",Map.of("chat_id",chatId,"text",texto,"disable_web_page_preview",true)); }
        catch(Exception e) { log.warn("Falha ao enviar mensagem ao Telegram; tipo={}",e.getClass().getSimpleName()); }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void registrarWebhook() {
        if(!ativo()) { log.info("Telegram desligado (TELEGRAM_BOT_TOKEN não configurado)."); return; }
        if(urlPublica.isBlank()) { log.warn("Telegram: defina a URL pública (RENDER_EXTERNAL_URL ou APP_URL_PUBLICA) para registrar o webhook."); return; }
        try {
            JsonNode r=chamar("setWebhook",Map.of("url",urlPublica+"/telegram/webhook","secret_token",segredo,
                "allowed_updates",java.util.List.of("message"),"drop_pending_updates",false));
            log.info("Webhook do Telegram registrado: {}",r.path("ok").asBoolean());
            chamar("setMyCommands",Map.of("commands",java.util.List.of(
                Map.of("command","ajuda","description","Exemplos de mensagens"),
                Map.of("command","saldo","description","Resumo do mês"),
                Map.of("command","desfazer","description","Apagar o último registro feito aqui"),
                Map.of("command","desconectar","description","Desligar este chat da conta"))));
            usuarioDoBot();
        } catch(Exception e) { log.warn("Não foi possível registrar o webhook do Telegram; tipo={}",e.getClass().getSimpleName()); }
    }

    private JsonNode chamar(String metodo,Map<String,Object> corpo) throws Exception {
        HttpRequest req=HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot"+token+"/"+metodo))
            .timeout(Duration.ofSeconds(15)).header("Content-Type","application/json")
            .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(corpo))).build();
        HttpResponse<String> res=http.send(req,HttpResponse.BodyHandlers.ofString());
        if(res.statusCode()!=200) throw new IllegalStateException("Telegram HTTP "+res.statusCode());
        return mapper.readTree(res.body());
    }
}
