import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

// Partida infinita: so termina quando o admin manda encerrar.
// Ai mostra o podio por alguns segundos e comeca uma nova.
//
// [CONCEITO: Pool de Threads > schedule + ScheduledFuture.cancel]
// O fim do intervalo e agendado com schedule(), que roda uma unica vez.
// Nenhuma thread fica esperando o tempo passar.
//
// Chamado pelas threads dos jogadores (reiniciar), pela thread do admin
// (encerrar) e pelo pool agendador (fim do intervalo), por isso synchronized.
// Ordem dos locks: Partida -> Mundo.
public class Partida {
    private final ScheduledExecutorService agendador;
    private final Mundo mundo;
    private final int segundosDeIntervalo;

    private ScheduledFuture<?> proximaPartida;  // tarefa agendada para o fim do intervalo
    private boolean emIntervalo;

    public Partida(ScheduledExecutorService agendador, Mundo mundo, int segundosDeIntervalo) {
        this.agendador = agendador;
        this.mundo = mundo;
        this.segundosDeIntervalo = segundosDeIntervalo;
    }

    // Comeca uma partida nova (a primeira, quando o primeiro jogador entra).
    public synchronized void reiniciar() {
        if (proximaPartida != null) {
            proximaPartida.cancel(false);
        }
        emIntervalo = false;
        mundo.comecarPartida();
        System.out.println("[partida] comecou");
    }

    // Botao do painel de admin. Devolve false se ja estiver no intervalo.
    public synchronized boolean encerrar() {
        if (emIntervalo) {
            return false;
        }
        emIntervalo = true;
        mundo.terminarPartida();
        proximaPartida = agendador.schedule(this::reiniciar, segundosDeIntervalo, TimeUnit.SECONDS);
        System.out.println("[partida] encerrada pelo admin; nova em " + segundosDeIntervalo + " s");
        return true;
    }
}
