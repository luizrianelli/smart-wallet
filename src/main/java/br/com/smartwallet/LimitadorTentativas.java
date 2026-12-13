package br.com.smartwallet;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Contador de tentativas em janela deslizante, em memória.
 * Usado para limitar login, cadastro, troca de senha e chamadas à IA.
 * O app roda em uma única instância; se um dia rodar em várias, troque por um armazenamento compartilhado.
 */
@Component
public class LimitadorTentativas {
    private static final long RETENCAO_MAXIMA=Duration.ofHours(2).toMillis();
    private static final int LIMPAR_ACIMA_DE=20_000;
    private final Map<String,Deque<Long>> eventos=new ConcurrentHashMap<>();
    private final LongSupplier relogio;

    @Autowired
    public LimitadorTentativas() { this(System::currentTimeMillis); }
    LimitadorTentativas(LongSupplier relogio) { this.relogio=relogio; }

    /** Registra a tentativa e diz se ela ainda cabe no limite. */
    public boolean permitir(String chave,int limite,Duration janela) {
        long agora=relogio.getAsLong();
        Deque<Long> fila=eventos.computeIfAbsent(chave,k->new ArrayDeque<>());
        synchronized(fila) {
            descartarAntigos(fila,agora,janela.toMillis());
            if(fila.size()>=limite) return false;
            fila.addLast(agora);
        }
        limparSeNecessario(agora);
        return true;
    }

    /** Diz se a chave já atingiu o limite, sem registrar nova tentativa. */
    public boolean excedido(String chave,int limite,Duration janela) {
        Deque<Long> fila=eventos.get(chave);
        if(fila==null) return false;
        synchronized(fila) {
            descartarAntigos(fila,relogio.getAsLong(),janela.toMillis());
            return fila.size()>=limite;
        }
    }

    public void registrar(String chave) {
        long agora=relogio.getAsLong();
        Deque<Long> fila=eventos.computeIfAbsent(chave,k->new ArrayDeque<>());
        synchronized(fila) { fila.addLast(agora); }
        limparSeNecessario(agora);
    }

    public void limpar(String chave) { eventos.remove(chave); }

    private static void descartarAntigos(Deque<Long> fila,long agora,long janela) {
        while(!fila.isEmpty() && agora-fila.peekFirst()>=janela) fila.pollFirst();
    }

    private void limparSeNecessario(long agora) {
        if(eventos.size()<=LIMPAR_ACIMA_DE) return;
        eventos.entrySet().removeIf(e->{
            Deque<Long> fila=e.getValue();
            synchronized(fila) { return fila.isEmpty() || agora-fila.peekLast()>=RETENCAO_MAXIMA; }
        });
    }
}
