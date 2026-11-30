package br.com.smartwallet;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatConsultaService {
    private final ChatConsultaContexto contexto;
    private final GeminiClient gemini;
    private final ObjectMapper mapper;
    public ChatConsultaService(ChatConsultaContexto contexto,GeminiClient gemini,ObjectMapper mapper){this.contexto=contexto;this.gemini=gemini;this.mapper=mapper;}
    public ChatConsultaController.Resposta responder(Long usuario,ChatConsultaController.Pergunta pergunta){
        ChatConsultaContexto.Contexto dados=contexto.obter(usuario);
        try{
            String conversa=mapper.writeValueAsString(Map.of("historico",pergunta.historico()==null?List.of():pergunta.historico(),"mensagemAtual",pergunta.mensagem().trim()));
            String resposta=gemini.conversar(mapper.writeValueAsString(dados),conversa);
            return new ChatConsultaController.Resposta(resposta,dados.atual().mes(),dados.atual().saldoDisponivel(),Instant.now());
        }catch(JsonProcessingException e){throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Não foi possível preparar os dados da conversa.");}
    }
}
