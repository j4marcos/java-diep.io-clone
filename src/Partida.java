import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

// Controla o tempo das partidas: JOGANDO (alguns minutos) -> INTERVALO com
// podio (alguns segundos) -> nova partida -> ...
//
// [CONCEITO: Pool de Threads > schedule (execucao unica) + ScheduledFuture.cancel]
// Nenhuma thread fica parada esperando o tempo passar: cada etapa agenda a
// proxima com schedule(), que roda UMA vez depois do atraso pedido, em uma
// thread do pool agendador. O ScheduledFuture devolvido permite cancelar.
//
// Quem chama estes metodos:
//   - as threads dos jogadores (reiniciar, quando alguem entra no servidor vazio)
//   - as threads do pool agendador (terminar / comecar, quando o tempo acaba)
// Por isso os metodos sao synchronized. Ordem dos locks: Partida -> Mundo
// (o Mundo nunca chama a Partida, entao nao ha risco de deadlock).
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

    // Por que conferir a etapa: cancel() NAO para uma tarefa que ja comecou a
    // rodar. Se o tempo acabar no mesmo instante de um reiniciar(), esta tarefa
    // pode estar esperando o lock enquanto a partida nova e criada; quando ela
    // entrar, a etapa ja mudou e ela simplesmente nao faz nada.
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
