package br.com.smartwallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class TelegramController {
    private static final Logger log=LoggerFactory.getLogger(TelegramController.class);
    private final TelegramClient telegram;
    private final TelegramService service;
    public TelegramController(TelegramClient telegram,TelegramService service) { this.telegram=telegram;this.service=service; }

    /** Chamado pelo Telegram a cada mensagem. Só aceita chamadas com o segredo combinado no setWebhook. */
    @PostMapping("/telegram/webhook")
    public ResponseEntity<Void> webhook(@RequestHeader(value="X-Telegram-Bot-Api-Secret-Token",required=false) String segredo,
            @RequestBody JsonNode update) {
        if(!telegram.segredoConfere(segredo)) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        JsonNode msg=update.path("message");
        long chatId=msg.path("chat").path("id").asLong(0);
        boolean privado="private".equals(msg.path("chat").path("type").asText());
        if(chatId!=0 && privado && msg.path("text").isTextual()) {
            try { service.receber(chatId,msg.path("text").asText()); }
            catch(Exception e) {
                log.warn("Falha ao processar mensagem do Telegram; tipo={}",e.getClass().getSimpleName());
                telegram.enviar(chatId,"Não consegui registrar agora. Tente de novo em instantes.");
            }
        } else if(chatId!=0 && privado) {
            telegram.enviar(chatId,"Por enquanto eu só entendo mensagens de texto, como: gastei 30 com cinema.");
        }
        return ResponseEntity.ok().build();
    }

    @GetMapping("/conta/telegram")
    public TelegramService.Status status(@AuthenticationPrincipal Jwt jwt) { return service.status(WalletController.user(jwt)); }

    @PostMapping("/conta/telegram/codigo")
    public TelegramService.Codigo codigo(@AuthenticationPrincipal Jwt jwt) {
        if(!telegram.ativo()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"O bot do Telegram ainda não foi configurado no servidor.");
        return service.gerarCodigo(WalletController.user(jwt));
    }

    @DeleteMapping("/conta/telegram") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desconectar(@AuthenticationPrincipal Jwt jwt) { service.desconectar(WalletController.user(jwt)); }
}
