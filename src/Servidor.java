import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

// Servidor do jogo.
//
// Threads usadas:
//   - main: fica no accept() esperando novos jogadores        (slide Sockets)
//   - 1 thread virtual por jogador: le os comandos dele       (slide Sockets / Threads Virtuais)
//   - 2 threads do pool agendado (agendador-1, agendador-2)   (slide Pool de Threads)
//     que executam as tarefas agendadas: relogio do jogo, criacao de formas
//     e o fim/inicio das partidas
//   - threads virtuais de envio: uma por envio de estado      (slide Threads Virtuais)
//   - 1 thread de plataforma por bot (bot-1, bot-2, ...)      (slide Threads de Plataforma)
//   - 1 thread "admin" que atende o painel na porta 4445      (slide Sockets)
//
// Como rodar: java -cp out Servidor          (partidas de 180 s, sala completada com 3 bots)
//             java -cp out Servidor 60       (partidas de 60 s, bom para testar)
//             java -cp out Servidor 60 6     (60 s e pelo menos 6 tanques; 0 = sem bots)
public class Servidor {
    public static final int PORTA = 4444;
    public static final int MS_POR_TICK = 33; // ~30 atualizacoes por segundo

    public static final int SEGUNDOS_DE_INTERVALO = 10; // podio entre partidas

    public static void main(String[] args) throws IOException {
        int segundosDePartida = 180;
        if (args.length > 0) {
            segundosDePartida = Integer.parseInt(args[0]);
        }
        int minimoDeTanques = 3;
        if (args.length > 1) {
            minimoDeTanques = Integer.parseInt(args[1]);
        }

        Mundo mundo = new Mundo();

        // [CONCEITO: Pool de Threads > newScheduledThreadPool]
        // Um pool de 2 threads executa TODAS as tarefas agendadas do jogo.
        // A fabrica de threads (ThreadFactory) so serve para dar nomes legiveis:
        // agendador-1 e agendador-2, em vez de pool-1-thread-1...
        ScheduledExecutorService agendador = Executors.newScheduledThreadPool(2,
                Thread.ofPlatform().name("agendador-", 1).factory());

        // [CONCEITO: Pool de Threads > scheduleAtFixedRate]
        // Relogio do jogo: a cada 33 ms, atualiza o mundo e envia o estado a todos.
        // "Fixed rate": o relogio precisa de ritmo constante (sempre 30x por segundo).
        agendador.scheduleAtFixedRate(() -> {
            // try/catch importante: se uma excecao escapar daqui, o agendador
            // cancela a tarefa em silencio e o jogo "congela".
            try {
                long inicio = System.nanoTime();
                mundo.atualizar();
                mundo.enviarEstadoParaTodos();
                mundo.registrarTempoDoTick((System.nanoTime() - inicio) / 1_000_000.0);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, 0, MS_POR_TICK, TimeUnit.MILLISECONDS);

        // [CONCEITO: Pool de Threads > scheduleWithFixedDelay]
        // Cria uma forma nova 500 ms depois de terminar de criar a anterior.
        // "Fixed delay": aqui so importa o intervalo entre uma e outra, nao o ritmo.
        agendador.scheduleWithFixedDelay(mundo::criarForma, 0, 500, TimeUnit.MILLISECONDS);

        // Partidas com tempo: usam schedule() (execucao unica) no mesmo pool.
        // A primeira partida comeca quando o primeiro jogador entra (AtendeJogador).
        Partida partida = new Partida(agendador, mundo, segundosDePartida, SEGUNDOS_DE_INTERVALO);

        // Bots completam a sala ate o minimo de tanques (cada um e uma thread).
        Bots bots = new Bots(mundo, minimoDeTanques);
        bots.ajustar();

        Thread.ofPlatform().name("admin").start(new ServidorAdmin(mundo));

        // [CONCEITO: Sockets > ServerSocket + accept (servidor concorrente)]
        // Socket de acesso: aceita conexoes para sempre.
        ServerSocket servidor = new ServerSocket(PORTA);
        System.out.println("Servidor rodando na porta " + PORTA);

        // [CONCEITO: Threads Virtuais > Thread.Builder (ofVirtual + name)]
        // Construtor de threads virtuais com nome numerado: conexao-1, conexao-2, ...
        Thread.Builder construtor = Thread.ofVirtual().name("conexao-", 1);

        while (true) {
            Socket conexao = servidor.accept();
            // [CONCEITO: Threads Virtuais > uma thread virtual por jogador]
            construtor.start(new AtendeJogador(conexao, mundo, partida, bots));
        }
    }
}
