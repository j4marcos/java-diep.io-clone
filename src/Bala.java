// Um tiro voando pela arena.
public class Bala {
    public static final int RAIO = 5;
    public static final int VELOCIDADE = 10;  // pixels por tick
    public static final int DURACAO = 60;     // ticks ate sumir (~2 segundos, sem classe)
    public static final int DANO = 20;        // dano base (sem upgrade)

    double x, y;
    double vx, vy;      // velocidade em x e em y
    int donoId;         // quem atirou (para nao acertar a si mesmo e para dar o ponto)
    int dano;           // depende dos upgrades de quem atirou
    int tempoRestante;  // ticks ate sumir

    // velocidade e duracao mudam com a classe do tanque (ver Mundo.disparar)
    public Bala(double x, double y, double angulo, int donoId, int dano,
                double velocidade, int duracao) {
        this.x = x;
        this.y = y;
        this.vx = Math.cos(angulo) * velocidade;
        this.vy = Math.sin(angulo) * velocidade;
        this.donoId = donoId;
        this.dano = dano;
        this.tempoRestante = duracao;
    }
}
