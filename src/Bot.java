// Tanque controlado pelo computador. Cada bot roda na sua thread (Bots.criar).
// Parecido com o AtendeJogador, mas em vez de ler comandos do socket ele
// decide sozinho a cada 100 ms, usando os mesmos metodos do Mundo.
//
// [CONCEITO: Threads de Plataforma > sleep + interrupt]
// Para parar o bot, Bots chama interrupt(): o sleep() lanca InterruptedException
// (ou o laco ve Thread.interrupted()) e o bot sai do mundo.
public class Bot implements Runnable {
    public static final int MS_ENTRE_DECISOES = 100;

    private final Mundo mundo;
    private final Jogador jogador;

    public Bot(Mundo mundo, Jogador jogador) {
        this.mundo = mundo;
        this.jogador = jogador;
    }

    public void run() {
        jogador.thread = Thread.currentThread();
        mundo.adicionar(jogador);
        System.out.println("[bot] " + jogador.nome + " entrou. Thread: " + Thread.currentThread());
        try {
            while (!Thread.interrupted()) {
                pensar();
                Thread.sleep(MS_ENTRE_DECISOES);
            }
        } catch (InterruptedException e) {
            // interrupt() chegou enquanto o bot dormia: hora de parar
        } finally {
            mundo.remover(jogador);
            System.out.println("[bot] " + jogador.nome + " saiu.");
        }
    }

    // Uma decisao: para onde andar, onde mirar e se atira.
    private void pensar() {
        double[] alvo = mundo.escolherAlvo(jogador);
        if (alvo == null) {
            mundo.mover(jogador, 0, 0);
            mundo.atirar(jogador, false);
            return;
        }
        double alvoX = alvo[0], alvoY = alvo[1];
        double dx = alvoX - alvo[2];
        double dy = alvoY - alvo[3];
        double distancia = Math.sqrt(dx * dx + dy * dy);

        // Aproxima ate ~200 px; se ficar perto demais (< 120 px), recua.
        int moverX = sinal(dx), moverY = sinal(dy);
        if (distancia < 120) {
            moverX = -moverX;
            moverY = -moverY;
        } else if (distancia < 200) {
            moverX = 0;
            moverY = 0;
        }
        mundo.mover(jogador, moverX, moverY);

        // Mira com um pouco de erro, para o bot poder ser vencido.
        int erroX = (int) ((Math.random() - 0.5) * 40);
        int erroY = (int) ((Math.random() - 0.5) * 40);
        mundo.mirar(jogador, (int) alvoX + erroX, (int) alvoY + erroY);
        mundo.atirar(jogador, distancia < 450);

        // Gasta pontos e escolhe classe ao acaso (o Mundo ignora se nao puder).
        mundo.melhorar(jogador, (int) (Math.random() * 4));
        mundo.escolherClasse(jogador, 1 + (int) (Math.random() * 3));
    }

    // -1, 0 ou 1, com uma folga de 10 px para o bot nao ficar tremendo no lugar.
    private static int sinal(double valor) {
        if (valor > 10) return 1;
        if (valor < -10) return -1;
        return 0;
    }
}
