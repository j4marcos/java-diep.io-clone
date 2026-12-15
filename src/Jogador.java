import java.io.DataOutputStream;

// Um tanque controlado por um jogador conectado.
// Esta classe so guarda dados (e faz contas simples com eles); quem altera
// esses dados e a classe Mundo.
public class Jogador {
    public static final int RAIO = 20;        // tamanho do tanque (pixels)
    public static final int VELOCIDADE = 4;   // pixels por tick (sem upgrade)
    public static final int VIDA_MAXIMA = 100; // (sem upgrade)

    public static final int NIVEL_MAXIMO = 15;
    public static final int UPGRADE_MAXIMO = 5;  // cada atributo vai de 0 a 5

    // Atributos que podem ser melhorados (indice do vetor "upgrades";
    // tambem e o numero enviado em "UPGRADE n" e a tecla n+1 no cliente)
    public static final int UP_RECARGA = 0;
    public static final int UP_DANO = 1;
    public static final int UP_VELOCIDADE = 2;
    public static final int UP_VIDA = 3;
    public static final String[] NOME_UPGRADE = {"Recarga", "Dano", "Velocidade", "Vida"};

    // Classes de tanque. Todo mundo comeca BASICO; no NIVEL_CLASSE escolhe uma
    // das outras (comando "CLASSE n"), uma vez so.
    public static final int BASICO = 0;
    public static final int DUPLO = 1;         // dois canhoes lado a lado
    public static final int SNIPER = 2;        // tiro lento, forte e de longe
    public static final int METRALHADORA = 3;  // muitos tiros fracos e espalhados
    public static final String[] NOME_CLASSE = {"Basico", "Duplo", "Sniper", "Metralhadora"};
    public static final int NIVEL_CLASSE = 5;

    int id;
    String nome;
    DataOutputStream saida;   // para o servidor enviar mensagens (null = bot)
    boolean enviando;         // ja existe um envio de estado em andamento para ele?
    Thread thread;            // thread que controla este jogador (para o painel de admin)
    String endereco = "-";    // IP:porta do cliente ("-" para bots)

    double x, y;              // posicao na arena
    int dx, dy;               // direcao do movimento (-1, 0 ou 1)
    double angulo;            // para onde o canhao aponta (radianos)
    boolean atirando;         // botao do mouse pressionado?
    int recarga;              // ticks que faltam para poder atirar de novo
    int vida = VIDA_MAXIMA;
    int pontos;               // abates (quantos tanques destruiu)
    int xp;                   // experiencia: destruir formas e tanques da XP
    int nivel = 1;
    int pontosDeUpgrade;      // ganha 1 a cada nivel; gasta com "UPGRADE n"
    int[] upgrades = new int[4];
    int classe = BASICO;
    int tempoMorto;           // ticks que faltam para renascer (0 = vivo)
    String destruidoPor = ""; // quem destruiu este tanque por ultimo

    public Jogador(int id, String nome, DataOutputStream saida) {
        this.id = id;
        this.nome = nome;
        this.saida = saida;
    }

    // Bots nao tem conexao: sao controlados por uma thread do servidor (Bot).
    boolean ehBot() {
        return saida == null;
    }

    // XP total necessario para chegar ao nivel n: 0, 20, 60, 120, 200, ...
    public static int xpParaNivel(int n) {
        return 10 * n * (n - 1);
    }

    // ---------- atributos calculados a partir dos upgrades ----------

    int tempoRecarga() {
        int ticks = Mundo.TEMPO_RECARGA - upgrades[UP_RECARGA];   // 10 -> 5 ticks
        if (classe == SNIPER) ticks = ticks * 2;
        if (classe == METRALHADORA) ticks = ticks / 2;
        return ticks;
    }

    int dano() {
        return Bala.DANO + upgrades[UP_DANO] * 6;                 // 20 -> 50
    }

    double velocidade() {
        return VELOCIDADE + upgrades[UP_VELOCIDADE] * 0.6;       // 4 -> 7 px/tick
    }

    int vidaMaxima() {
        return VIDA_MAXIMA + upgrades[UP_VIDA] * 30;              // 100 -> 250
    }
}
