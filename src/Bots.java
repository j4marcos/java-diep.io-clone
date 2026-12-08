import java.util.ArrayList;

// Mantem a sala com pelo menos N tanques: se ha poucos humanos, completa com
// bots; quando um humano entra, um bot sai; quando um humano sai, um bot volta.
//
// [CONCEITO: Threads de Plataforma > new Thread, setDaemon, setPriority, interrupt, join]
//
// Chamado pelas threads dos jogadores (quando entram/saem) e pela main (ao
// subir o servidor), por isso ajustar() e synchronized.
public class Bots {
    private static final String[] NOMES = {"Rex", "Zeca", "Lia", "Tico", "Nina", "Beto", "Duda", "Juca"};

    private final Mundo mundo;
    private final int minimoDeTanques;
    private final ArrayList<Thread> threads = new ArrayList<>();
    private int criados;  // so para dar nomes diferentes: bot-1, bot-2, ...

    public Bots(Mundo mundo, int minimoDeTanques) {
        this.mundo = mundo;
        this.minimoDeTanques = minimoDeTanques;
    }

    // Cria ou encerra bots ate: bots = minimo - humanos (nunca negativo).
    public synchronized void ajustar() {
        int desejados = Math.max(0, minimoDeTanques - mundo.quantidadeDeHumanos());
        while (threads.size() < desejados) {
            criar();
        }
        while (threads.size() > desejados) {
            encerrarUm();
        }
    }

    private void criar() {
        criados++;
        String nome = "Bot " + NOMES[(criados - 1) % NOMES.length];
        Jogador jogador = new Jogador(mundo.novoId(), nome, null); // sem socket

        Thread t = new Thread(new Bot(mundo, jogador), "bot-" + criados);
        // Daemon: a JVM nao espera threads daemon para terminar. Se o servidor
        // fechar, os bots morrem junto em vez de manter o programa vivo.
        t.setDaemon(true);
        // Prioridade minima: um "pedido" ao sistema operacional para preferir
        // as outras threads (relogio, jogadores humanos). E so uma dica.
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
        threads.add(t);
    }

    private void encerrarUm() {
        Thread t = threads.remove(threads.size() - 1);
        t.interrupt();   // pede para o bot parar (ver Bot.run)
        try {
            // join: espera a thread do bot terminar (no maximo 1 s), para que ele
            // ja tenha saido do mundo quando ajustar() retornar.
            t.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // repassa o pedido de parada
        }
        if (t.isAlive()) {
            System.out.println("[bot] " + t.getName() + " demorou para parar");
        }
    }
}
