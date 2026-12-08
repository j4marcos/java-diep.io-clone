// Um tiro voando pela arena.
public class Bala {
    public static final int RAIO = 5;
    public static final int VELOCIDADE = 10;  // pixels por tick
    public static final int DURACAO = 60;     // ticks ate sumir (~2 segundos)
    public static final int DANO = 20;        // dano base (sem upgrade)

    double x, y;
    double vx, vy;      // velocidade em x e em y
    int donoId;         // quem atirou (para nao acertar a si mesmo e para dar o ponto)
    int dano;           // depende dos upgrades de quem atirou
    int tempoRestante = DURACAO;

    public Bala(double x, double y, double angulo, int donoId, int dano) {
        this.x = x;
        this.y = y;
        this.vx = Math.cos(angulo) * VELOCIDADE;
        this.vy = Math.sin(angulo) * VELOCIDADE;
        this.donoId = donoId;
        this.dano = dano;
    }
}
