// Uma forma geometrica parada na arena. Destruir uma forma da XP a quem atirou.
// Esta classe so guarda dados; quem altera esses dados e a classe Mundo.
public class Forma {
    public static final int QUADRADO = 0;
    public static final int TRIANGULO = 1;
    public static final int PENTAGONO = 2;

    // Atributos de cada tipo (o indice do vetor e o tipo da forma)
    public static final int[] RAIO = {14, 14, 24};
    public static final int[] VIDA = {20, 40, 200};
    public static final int[] XP   = {10, 25, 100};

    int tipo;
    double x, y;
    int vida;

    public Forma(int tipo, double x, double y) {
        this.tipo = tipo;
        this.x = x;
        this.y = y;
        this.vida = VIDA[tipo];
    }
}
