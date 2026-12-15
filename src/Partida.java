import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

// Tempo das partidas: jogando -> intervalo com podio -> nova partida -> ...
//
// [CONCEITO: Pool de Threads > schedule + ScheduledFuture.cancel]
// Cada etapa agenda a proxima com schedule(), que roda uma unica vez depois
// do tempo pedido. Nenhuma thread fica esperando o tempo passar.
//
// Chamado pelas threads dos jogadores (reiniciar) e pelo pool agendador
// (terminar, comecar), por isso synchronized. Ordem dos locks: Partida -> Mundo.
public class Partida {
    private final ScheduledExecutorService agendador;
    private final Mundo mundo;
    private final int segundosDeJogo;
    private final int segundosDeIntervalo;

    private ScheduledFuture<?> proximaEtapa;  // tarefa agendada para a proxima troca
    private int etapa;                        // numero da etapa atual (so aumenta)

    public Partida(ScheduledExecutorService agendador, Mundo mundo,
                   int segundosDeJogo, int segundosDeIntervalo) {
        this.agendador = agendador;
        this.mundo = mundo;
        this.segundosDeJogo = segundosDeJogo;
        this.segundosDeIntervalo = segundosDeIntervalo;
    }

    // Comeca uma partida nova e agenda o fim dela.
    public synchronized void comecar() {
        etapa++;
        int minhaEtapa = etapa;
        mundo.comecarPartida(segundosDeJogo);
        proximaEtapa = agendador.schedule(() -> terminar(minhaEtapa),
                segundosDeJogo, TimeUnit.SECONDS);
        System.out.println("[partida] comecou (" + segundosDeJogo + " s)");
    }

    // Alguem entrou com o servidor vazio: em vez de cair no fim de uma partida
    // sem ninguem, cancela o que estava agendado e comeca do zero.
    // (Tambem e assim que a primeira partida comeca.)
    public synchronized void reiniciar() {
        if (proximaEtapa != null) {
            proximaEtapa.cancel(false);
        }
        comecar();
    }

    // ---------- tarefas agendadas (rodam em uma thread do pool) ----------

    // cancel() nao para uma tarefa que ja comecou. Se o tempo acabar junto com
    // um reiniciar(), esta tarefa chega atrasada: a etapa mudou e ela nao faz nada.
    private synchronized void terminar(int etapaAgendada) {
        if (etapaAgendada != etapa) return;
        etapa++;
        int minhaEtapa = etapa;
        mundo.terminarPartida(segundosDeIntervalo);
        proximaEtapa = agendador.schedule(() -> comecarSeAindaValer(minhaEtapa),
                segundosDeIntervalo, TimeUnit.SECONDS);
        System.out.println("[partida] terminou; proxima em " + segundosDeIntervalo + " s");
    }

    private synchronized void comecarSeAindaValer(int etapaAgendada) {
        if (etapaAgendada != etapa) return;
        comecar();
    }
}
