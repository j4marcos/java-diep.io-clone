import java.io.DataOutputStream;

// Um tanque controlado por um jogador conectado.
// Esta classe so guarda dados; quem altera esses dados e a classe Mundo.
public class Jogador {
    public static final int RAIO = 20;        // tamanho do tanque (pixels)
    public static final int VELOCIDADE = 4;   // pixels por tick
    public static final int VIDA_MAXIMA = 100;

    int id;
    String nome;
    DataOutputStream saida;   // para o servidor enviar mensagens a este jogador
    boolean enviando;         // ja existe um envio de estado em andamento para ele?

    double x, y;              // posicao na arena
    int dx, dy;               // direcao do movimento (-1, 0 ou 1)
    double angulo;            // para onde o canhao aponta (radianos)
    boolean atirando;         // botao do mouse pressionado?
    int recarga;              // ticks que faltam para poder atirar de novo
    int vida = VIDA_MAXIMA;
    int pontos;               // abates (quantos tanques destruiu)
    int xp;                   // experiencia: destruir formas e tanques da XP

    public Jogador(int id, String nome, DataOutputStream saida) {
        this.id = id;
        this.nome = nome;
        this.saida = saida;
    }
}
