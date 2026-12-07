import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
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

        // ESTADO;J,id,x,y,angulo,vida,pontos,nome;...;B,x,y;...
        String[] itens = getEstado().split(";");
        String placar = "";

        for (int i = 1; i < itens.length; i++) {
            String[] c = itens[i].split(",");

            if (c[0].equals("B")) {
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
                int pontos = Integer.parseInt(c[6]);
                String nome = c.length > 7 ? c[7] : "";
                desenharTanque(g, x, y, angulo, vida, nome, id == meuId);
                placar += nome + ": " + pontos + "\n";
            }
        }

        // placar no canto
        g.setColor(Color.BLACK);
        int linha = 20;
        g.drawString("PLACAR", 10, linha);
        for (String texto : placar.split("\n")) {
            linha += 16;
            g.drawString(texto, 10, linha);
        }
    }

    private void desenharTanque(Graphics2D g, int x, int y, double angulo, int vida,
                                String nome, boolean souEu) {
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
        g.fillRect(x - r, y + r + 6, largura * vida / Jogador.VIDA_MAXIMA, 5);

        // nome em cima
        g.setColor(Color.BLACK);
        g.drawString(nome, x - r, y - r - 6);
    }

    // ===================== TECLADO =====================

    @Override
    public void keyPressed(KeyEvent e) {
        mudarTecla(e.getKeyCode(), true);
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
