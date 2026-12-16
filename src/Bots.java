import java.util.ArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

// Completa a sala com bots ate N tanques. Entrou humano, sai um bot;
// saiu humano, volta um bot.
//
// [CONCEITO: Pool de Threads > scheduleWithFixedDelay + ScheduledFuture.cancel]
public class Bots {
    private static final String[] NOMES = {"Rex", "Zeca", "Lia", "Tico", "Nina", "Beto", "Duda", "Juca"};

    private final ScheduledExecutorService agendador;
    private final Mundo mundo;
    private final int minimoDeTanques;
    private final ArrayList<Jogador> jogadores = new ArrayList<>();
    // tarefas.get(i) e a tarefa agendada que controla jogadores.get(i)
    private final ArrayList<ScheduledFuture<?>> tarefas = new ArrayList<>();
    private int criados;  // so para dar nomes diferentes

    public Bots(ScheduledExecutorService agendador, Mundo mundo, int minimoDeTanques) {
        this.agendador = agendador;
        this.mundo = mundo;
        this.minimoDeTanques = minimoDeTanques;
    }

    // Cria ou encerra bots ate: bots = minimo - humanos (nunca negativo).
    public synchronized void ajustar() {
        int desejados = Math.max(0, minimoDeTanques - mundo.quantidadeDeHumanos());
        while (jogadores.size() < desejados) {
            criar();
        }
        while (jogadores.size() > desejados) {
            encerrarUm();
        }
    }

    private void criar() {
        criados++;
        String nome = "Bot " + NOMES[(criados - 1) % NOMES.length];
        Jogador jogador = new Jogador(mundo.novoId(), nome, null); // sem socket
        mundo.adicionar(jogador);

        // "Fixed delay": a proxima decisao e 100 ms depois de terminar a anterior.
        tarefas.add(agendador.scheduleWithFixedDelay(new Bot(mundo, jogador),
                0, Bot.MS_ENTRE_DECISOES, TimeUnit.MILLISECONDS));
        jogadores.add(jogador);
        System.out.println("[bot] " + jogador.nome + " entrou.");
    }

    private void encerrarUm() {
        int ultimo = jogadores.size() - 1;
        // cancel(false): nao havera novas decisoes. Uma que ja esteja rodando
        // termina, sem efeito no jogo porque o bot ja saiu do mundo.
        tarefas.remove(ultimo).cancel(false);
        Jogador jogador = jogadores.remove(ultimo);
        mundo.remover(jogador);
        System.out.println("[bot] " + jogador.nome + " saiu.");
    }
}
