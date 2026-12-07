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
//   - 1 thread do pool agendado: o "relogio" do jogo          (slide Pool de Threads)
//   - threads virtuais de envio: uma por envio de estado      (slide Threads Virtuais)
//
// Como rodar: java -cp out Servidor
public class Servidor {
    public static final int PORTA = 4444;
    public static final int MS_POR_TICK = 33; // ~30 atualizacoes por segundo

    public static void main(String[] args) throws IOException {
        Mundo mundo = new Mundo();

        // [CONCEITO: Pool de Threads > newScheduledThreadPool + scheduleAtFixedRate]
        // Relogio do jogo: a cada 33 ms, atualiza o mundo e envia o estado a todos.
        // A fabrica de threads (ThreadFactory) so serve para a thread do pool se
        // chamar "relogio" nos logs, em vez de "pool-1-thread-1".
        ScheduledExecutorService relogio = Executors.newScheduledThreadPool(1,
                Thread.ofPlatform().name("relogio").factory());
        relogio.scheduleAtFixedRate(() -> {
            // try/catch importante: se uma excecao escapar daqui, o agendador
            // cancela a tarefa em silencio e o jogo "congela".
            try {
                mundo.atualizar();
                mundo.enviarEstadoParaTodos();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, 0, MS_POR_TICK, TimeUnit.MILLISECONDS);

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
            construtor.start(new AtendeJogador(conexao, mundo));
        }
    }
}
