import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.io.DataOutputStream;
import java.io.IOException;
import javax.swing.JPanel;

// [EXTRA: Swing] Painel que desenha o jogo e le teclado/mouse.
//
// - JPanel: uma area da janela onde podemos desenhar (metodo paintComponent)
// - KeyListener: o Java chama keyPressed/keyReleased quando uma tecla e apertada/solta
// - MouseListener / MouseMotionListener: o Java chama quando o mouse clica/se move
//
// Esses metodos sao chamados pela thread do Swing, e so ela escreve no socket.
public class TelaJogo extends JPanel implements KeyListener, MouseListener, MouseMotionListener {
    private int meuId;
    private DataOutputStream out;
    private String estado = "ESTADO";   // ultimo estado recebido do servidor

    // teclas pressionadas (W A S D)
    private boolean cima, baixo, esquerda, direita;
    private int ultimoDx, ultimoDy;

    public TelaJogo(int meuId, DataOutputStream out) {
        this.meuId = meuId;
        this.out = out;
        setPreferredSize(new Dimension(Mundo.LARGURA, Mundo.ALTURA));
        setBackground(new Color(235, 235, 235));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        addMouseMotionListener(this);
    }

    // [EXTRA: synchronized (estado compartilhado entre 2 threads)]
    // O estado e escrito pela thread "leitor" e lido pela thread do Swing,
    // por isso os dois metodos sao synchronized.
    public synchronized void setEstado(String estado) {
        this.estado = estado;
    }

    private synchronized String getEstado() {
        return estado;
    }

    // Avisa o servidor que o jogador vai sair (chamado ao fechar a janela).
    // Tambem roda na thread do Swing, entao continua so ela escrevendo no socket.
    public void avisarSaida() {
        enviar("SAIR");
    }

    private void enviar(String msg) {
        try {
            out.writeUTF(msg);
        } catch (IOException e) {
            System.out.println("Erro ao enviar: " + e.getMessage());
        }
    }

    // ===================== DESENHO =====================

    @Override
    protected void paintComponent(Graphics g1) {
        super.paintComponent(g1);
        Graphics2D g = (Graphics2D) g1;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // grade de fundo
        g.setColor(new Color(220, 220, 220));
        for (int x = 0; x < Mundo.LARGURA; x += 40) g.drawLine(x, 0, x, Mundo.ALTURA);
        for (int y = 0; y < Mundo.ALTURA; y += 40) g.drawLine(0, y, Mundo.LARGURA, y);

        // ESTADO;F,...;J,id,x,y,angulo,vida,vidaMax,pontos,xp,nivel,nome;...;B,x,y;...;EU,...
        String[] itens = getEstado().split(";");
        String placar = "";
        int meuXp = 0, meuNivel = 1, meusPontosDeUpgrade = 0;
        int[] meusUpgrades = new int[4];

        for (int i = 1; i < itens.length; i++) {
            String[] c = itens[i].split(",");

            if (c[0].equals("F")) {
                int tipo = Integer.parseInt(c[1]);
                int x = Integer.parseInt(c[2]);
                int y = Integer.parseInt(c[3]);
                int vidaPct = Integer.parseInt(c[4]);
                desenharForma(g, tipo, x, y, vidaPct);

            } else if (c[0].equals("B")) {
                int x = Integer.parseInt(c[1]);
                int y = Integer.parseInt(c[2]);
                g.setColor(new Color(60, 60, 60));
                g.fillOval(x - Bala.RAIO, y - Bala.RAIO, Bala.RAIO * 2, Bala.RAIO * 2);

            } else if (c[0].equals("J")) {
                int id = Integer.parseInt(c[1]);
                int x = Integer.parseInt(c[2]);
                int y = Integer.parseInt(c[3]);
                double angulo = Double.parseDouble(c[4]);
                int vida = Integer.parseInt(c[5]);
                int vidaMax = Integer.parseInt(c[6]);
                int pontos = Integer.parseInt(c[7]);
                int xp = Integer.parseInt(c[8]);
                int nivel = Integer.parseInt(c[9]);
                String nome = c.length > 10 ? c[10] : "";
                desenharTanque(g, x, y, angulo, vida, vidaMax, nome + " (nv " + nivel + ")", id == meuId);
                placar += nome + ": " + xp + " XP, " + pontos + " abates\n";
                if (id == meuId) {
                    meuXp = xp;
                    meuNivel = nivel;
                }

            } else if (c[0].equals("EU")) {
                // EU,pontosDeUpgrade,recarga,dano,velocidade,vida (so o meu)
                meusPontosDeUpgrade = Integer.parseInt(c[1]);
                for (int k = 0; k < meusUpgrades.length; k++) {
                    meusUpgrades[k] = Integer.parseInt(c[2 + k]);
                }
            }
        }

        desenharBarraDeXp(g, meuXp, meuNivel);
        desenharUpgrades(g, meusPontosDeUpgrade, meusUpgrades);

        // placar no canto
        g.setColor(Color.BLACK);
        int linha = 20;
        g.drawString("PLACAR", 10, linha);
        for (String texto : placar.split("\n")) {
            linha += 16;
            g.drawString(texto, 10, linha);
        }
    }

    // Barra de XP embaixo, no centro: quanto falta para o proximo nivel.
    private void desenharBarraDeXp(Graphics2D g, int xp, int nivel) {
        int largura = 300, altura = 14;
        int x = (Mundo.LARGURA - largura) / 2;
        int y = Mundo.ALTURA - altura - 10;

        double fracao = 1.0; // nivel maximo: barra cheia
        String texto = "Nivel " + nivel + " (maximo)";
        if (nivel < Jogador.NIVEL_MAXIMO) {
            int inicio = Jogador.xpParaNivel(nivel);
            int fim = Jogador.xpParaNivel(nivel + 1);
            fracao = (double) (xp - inicio) / (fim - inicio);
            texto = "Nivel " + nivel + "   " + xp + " / " + fim + " XP";
        }

        g.setColor(new Color(60, 60, 60));
        g.fillRoundRect(x, y, largura, altura, altura, altura);
        g.setColor(new Color(240, 200, 80));
        g.fillRoundRect(x, y, (int) (largura * fracao), altura, altura, altura);
        g.setColor(Color.WHITE);
        g.drawString(texto, x + 10, y + altura - 3);
    }

    // Painel de upgrades no canto inferior esquerdo: [tecla] nome e 5 quadradinhos.
    private void desenharUpgrades(Graphics2D g, int pontosDisponiveis, int[] upgrades) {
        int x = 10;
        int y = Mundo.ALTURA - 20 - upgrades.length * 18;

        g.setColor(pontosDisponiveis > 0 ? new Color(30, 130, 60) : Color.GRAY);
        g.drawString("Upgrades: " + pontosDisponiveis + " ponto(s)", x, y);

        for (int i = 0; i < upgrades.length; i++) {
            int linha = y + 18 * (i + 1);
            g.setColor(Color.BLACK);
            g.drawString("[" + (i + 1) + "] " + Jogador.NOME_UPGRADE[i], x, linha);
            for (int n = 0; n < Jogador.UPGRADE_MAXIMO; n++) {
                g.setColor(n < upgrades[i] ? new Color(80, 160, 230) : new Color(200, 200, 200));
                g.fillRect(x + 110 + n * 14, linha - 10, 12, 10);
            }
        }
    }

    // Cores das formas, pelo tipo: quadrado, triangulo, pentagono
    private static final Color[] COR_FORMA = {
        new Color(240, 200, 80), new Color(235, 110, 90), new Color(150, 110, 220)
    };
    private static final int[] LADOS_FORMA = {4, 3, 5};

    private void desenharForma(Graphics2D g, int tipo, int x, int y, int vidaPct) {
        int r = Forma.RAIO[tipo];
        int lados = LADOS_FORMA[tipo];

        // As formas giram devagar so no desenho: o angulo vem do relogio do
        // computador (o servidor nem sabe disso). x + y deixa cada uma em uma fase.
        double giro = System.currentTimeMillis() / 2000.0 + x + y;

        Polygon p = new Polygon();
        for (int i = 0; i < lados; i++) {
            double a = giro + i * 2 * Math.PI / lados;
            p.addPoint((int) (x + Math.cos(a) * r), (int) (y + Math.sin(a) * r));
        }
        g.setColor(COR_FORMA[tipo]);
        g.fillPolygon(p);
        g.setColor(COR_FORMA[tipo].darker());
        g.drawPolygon(p);

        // barra de vida so aparece depois do primeiro tiro
        if (vidaPct < 100) {
            g.setColor(Color.RED);
            g.fillRect(x - r, y + r + 4, r * 2, 3);
            g.setColor(Color.GREEN);
            g.fillRect(x - r, y + r + 4, r * 2 * vidaPct / 100, 3);
        }
    }

    private void desenharTanque(Graphics2D g, int x, int y, double angulo, int vida,
                                int vidaMax, String nome, boolean souEu) {
        int r = Jogador.RAIO;

        // canhao: uma linha grossa saindo do centro na direcao do angulo
        g.setStroke(new BasicStroke(12));
        g.setColor(Color.GRAY);
        int pontaX = (int) (x + Math.cos(angulo) * r * 1.6);
        int pontaY = (int) (y + Math.sin(angulo) * r * 1.6);
        g.drawLine(x, y, pontaX, pontaY);
        g.setStroke(new BasicStroke(1));

        // corpo: verde se for eu, laranja se for inimigo
        if (souEu) g.setColor(new Color(60, 170, 90));
        else g.setColor(new Color(230, 120, 40));
        g.fillOval(x - r, y - r, r * 2, r * 2);
        g.setColor(Color.DARK_GRAY);
        g.drawOval(x - r, y - r, r * 2, r * 2);

        // barra de vida embaixo
        int largura = r * 2;
        g.setColor(Color.RED);
        g.fillRect(x - r, y + r + 6, largura, 5);
        g.setColor(Color.GREEN);
        g.fillRect(x - r, y + r + 6, largura * vida / vidaMax, 5);

        // nome em cima
        g.setColor(Color.BLACK);
        g.drawString(nome, x - r, y - r - 6);
    }

    // ===================== TECLADO =====================

    @Override
    public void keyPressed(KeyEvent e) {
        mudarTecla(e.getKeyCode(), true);

        // teclas 1 a 4: gastar ponto de upgrade (UPGRADE 0 a UPGRADE 3)
        int tecla = e.getKeyCode();
        if (tecla >= KeyEvent.VK_1 && tecla <= KeyEvent.VK_4) {
            enviar("UPGRADE " + (tecla - KeyEvent.VK_1));
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        mudarTecla(e.getKeyCode(), false);
    }

    @Override
    public void keyTyped(KeyEvent e) {
        // nao usado
    }

    private void mudarTecla(int tecla, boolean apertada) {
        if (tecla == KeyEvent.VK_W) cima = apertada;
        if (tecla == KeyEvent.VK_S) baixo = apertada;
        if (tecla == KeyEvent.VK_A) esquerda = apertada;
        if (tecla == KeyEvent.VK_D) direita = apertada;

        int dx = 0, dy = 0;
        if (esquerda) dx--;
        if (direita) dx++;
        if (cima) dy--;
        if (baixo) dy++;

        // so envia se a direcao mudou (segurar a tecla repete o evento varias vezes)
        if (dx != ultimoDx || dy != ultimoDy) {
            ultimoDx = dx;
            ultimoDy = dy;
            enviar("MOVE " + dx + " " + dy);
        }
    }

    // ===================== MOUSE =====================

    @Override
    public void mouseMoved(MouseEvent e) {
        enviar("MIRA " + e.getX() + " " + e.getY());
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        enviar("MIRA " + e.getX() + " " + e.getY());
    }

    @Override
    public void mousePressed(MouseEvent e) {
        enviar("ATIRAR 1");
    }

    @Override
    public void mouseReleased(MouseEvent e) {
        enviar("ATIRAR 0");
    }

    @Override
    public void mouseClicked(MouseEvent e) {
        // nao usado
    }

    @Override
    public void mouseEntered(MouseEvent e) {
        // nao usado
    }

    @Override
    public void mouseExited(MouseEvent e) {
        // nao usado
    }
}
