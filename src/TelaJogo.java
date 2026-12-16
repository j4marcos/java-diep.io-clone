import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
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

    // Canto superior esquerdo da janela, em coordenadas do mapa.
    // So a thread do Swing usa (desenho e mouse).
    private int cameraX, cameraY;

    // Areas clicaveis da interface (em unidades da interface), preenchidas no
    // desenho; null = o botao nao esta na tela. So a thread do Swing usa.
    private final Rectangle[] botoesUpgrade = new Rectangle[Jogador.NOME_UPGRADE.length];
    private final Rectangle[] cartoesClasse = new Rectangle[3]; // Duplo, Sniper, Metralhadora

    public TelaJogo(int meuId, DataOutputStream out) {
        this.meuId = meuId;
        this.out = out;
        setPreferredSize(new Dimension(800, 600));  // tamanho inicial; a janela pode ser redimensionada
        setBackground(new Color(190, 190, 190)); // cor de fora do mapa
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

        // ESTADO,fase,segundos;F,...;J,id,x,y,angulo,vida,vidaMax,pontos,xp,nivel,classe,nome;...
        //   ;B,...;K,...;P,...;EU,...
        String[] itens = getEstado().split(";");
        moverCamera(itens);

        // daqui ate o translate de volta, desenhamos em coordenadas do mapa
        g.translate(-cameraX, -cameraY);
        desenharFundo(g);
        ArrayList<String[]> placar = new ArrayList<>();   // itens J, para ordenar depois
        ArrayList<String> avisos = new ArrayList<>();     // itens K
        ArrayList<String[]> podio = new ArrayList<>();    // itens P
        int segundosParaRenascer = 0;
        String destruidoPor = "";

        // cabecalho: ESTADO,fase
        String[] cabecalho = itens[0].split(",");
        boolean emIntervalo = cabecalho.length > 1 && cabecalho[1].equals("1");
        int meuXp = 0, meuNivel = 1, meusPontosDeUpgrade = 0, minhaClasse = Jogador.BASICO;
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
                int classe = Integer.parseInt(c[10]);
                String nome = c.length > 11 ? c[11] : "";
                if (vida > 0) { // tanque destruido (esperando renascer) nao aparece
                    desenharTanque(g, x, y, angulo, classe, vida, vidaMax,
                            nome + " (nv " + nivel + ")", id == meuId);
                }
                placar.add(c);
                if (id == meuId) {
                    meuXp = xp;
                    meuNivel = nivel;
                    minhaClasse = classe;
                }

            } else if (c[0].equals("K")) {
                avisos.add(c[1]);

            } else if (c[0].equals("P")) {
                podio.add(c);

            } else if (c[0].equals("EU")) {
                // EU,pontosDeUpgrade,recarga,dano,velocidade,vida (so o meu)
                meusPontosDeUpgrade = Integer.parseInt(c[1]);
                for (int k = 0; k < meusUpgrades.length; k++) {
                    meusUpgrades[k] = Integer.parseInt(c[2 + k]);
                }
                segundosParaRenascer = Integer.parseInt(c[6]);
                destruidoPor = c.length > 7 ? c[7] : ""; // split descarta o campo vazio no fim
            }
        }

        // daqui para baixo (placar, barras, avisos), coordenadas da janela
        g.translate(cameraX, cameraY);
        g.scale(escalaUi(), escalaUi()); // tudo da interface sai ampliado

        desenharBarraDeXp(g, meuXp, meuNivel);
        desenharUpgrades(g, meusPontosDeUpgrade, meusUpgrades);
        desenharPlacar(g, placar);
        desenharAvisos(g, avisos);

        // depois do placar e dos avisos, para os cartoes ficarem por cima
        boolean podeEscolher = !emIntervalo && minhaClasse == Jogador.BASICO
                && meuNivel >= Jogador.NIVEL_CLASSE;
        desenharEscolhaDeClasse(g, podeEscolher);

        if (emIntervalo) {
            desenharPodio(g, podio);
        } else if (segundosParaRenascer > 0) {
            desenharTelaDeMorte(g, destruidoPor, segundosParaRenascer);
        }
    }

    // Deixa o meu tanque no centro da janela, qualquer que seja o tamanho dela.
    // Antes do primeiro estado chegar, mostra o centro do mapa.
    private void moverCamera(String[] itens) {
        int centroX = Mundo.LARGURA / 2, centroY = Mundo.ALTURA / 2;
        for (String item : itens) {
            String[] c = item.split(",");
            if (c[0].equals("J") && Integer.parseInt(c[1]) == meuId) {
                centroX = Integer.parseInt(c[2]);
                centroY = Integer.parseInt(c[3]);
            }
        }
        cameraX = centroX - getWidth() / 2;
        cameraY = centroY - getHeight() / 2;
    }

    // Area do mapa com a grade por cima.
    private void desenharFundo(Graphics2D g) {
        g.setColor(new Color(235, 235, 235));
        g.fillRect(0, 0, Mundo.LARGURA, Mundo.ALTURA);
        g.setColor(new Color(220, 220, 220));
        for (int x = 0; x <= Mundo.LARGURA; x += 40) g.drawLine(x, 0, x, Mundo.ALTURA);
        for (int y = 0; y <= Mundo.ALTURA; y += 40) g.drawLine(0, y, Mundo.LARGURA, y);
    }

    // A interface (placar, barras, avisos) cresce junto com a janela:
    // de 1x (janela pequena) ate 2,2x (janela grande).
    private double escalaUi() {
        double escala = Math.min(getWidth() / 640.0, getHeight() / 480.0);
        return Math.max(1.0, Math.min(2.2, escala));
    }

    // Tamanho da janela medido nas unidades da interface ja ampliada.
    private int larguraUi() {
        return (int) Math.ceil(getWidth() / escalaUi());
    }

    private int alturaUi() {
        return (int) Math.ceil(getHeight() / escalaUi());
    }

    // Escurece a tela e mostra quem destruiu e quanto falta para renascer.
    private void desenharTelaDeMorte(Graphics2D g, String destruidoPor, int segundos) {
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRect(0, 0, larguraUi(), alturaUi());
        g.setColor(Color.WHITE);
        String titulo = destruidoPor.isEmpty() ? "Voce foi destruido!"
                : "Voce foi destruido por " + destruidoPor + "!";
        Font normal = g.getFont();
        g.setFont(normal.deriveFont(Font.BOLD, 22f));
        escreverNoCentro(g, titulo, alturaUi() / 2 - 10);
        g.setFont(normal);
        escreverNoCentro(g, "Renascendo em " + segundos + "...", alturaUi() / 2 + 18);
    }

    // Fim de partida: os 3 primeiros e o aviso de nova partida.
    private void desenharPodio(Graphics2D g, ArrayList<String[]> podio) {
        int largura = 320, altura = 60 + podio.size() * 22 + 30;
        int x = (larguraUi() - largura) / 2;
        int y = (alturaUi() - altura) / 2;
        g.setColor(new Color(30, 30, 30, 225));
        g.fillRoundRect(x, y, largura, altura, 16, 16);

        g.setColor(Color.WHITE);
        Font normal = g.getFont();
        g.setFont(normal.deriveFont(Font.BOLD, 20f));
        escreverNoCentro(g, "FIM DE PARTIDA", y + 32);
        g.setFont(normal);
        Color[] cores = {new Color(240, 200, 80), new Color(200, 200, 200), new Color(205, 130, 70)};
        int linha = y + 60;
        for (String[] c : podio) {
            // P,posicao,nome,xp,abates
            int posicao = Integer.parseInt(c[1]);
            g.setColor(cores[posicao - 1]);
            escreverNoCentro(g, posicao + "o  " + c[2] + "   " + c[3] + " XP, " + c[4] + " abates", linha);
            linha += 22;
        }
        g.setColor(Color.WHITE);
        escreverNoCentro(g, "Nova partida em instantes...", linha + 10);
    }

    private void escreverNoCentro(Graphics2D g, String texto, int y) {
        int largura = g.getFontMetrics().stringWidth(texto);
        g.drawString(texto, (larguraUi() - largura) / 2, y);
    }

    // Top 5 por XP no canto superior direito. Se eu nao estiver no top 5,
    // aparece uma linha extra com a minha posicao.
    private void desenharPlacar(Graphics2D g, ArrayList<String[]> placar) {
        // ordena do maior XP para o menor (campo 8 do item J)
        placar.sort((a, b) -> Integer.parseInt(b[8]) - Integer.parseInt(a[8]));

        int x = larguraUi() - 190;
        int linhas = Math.min(5, placar.size()) + 2;
        g.setColor(new Color(0, 0, 0, 60));   // fundo preto transparente
        g.fillRoundRect(x - 10, 6, 190, linhas * 16 + 4, 10, 10);

        g.setColor(Color.BLACK);
        g.drawString("TOP 5", x, 22);
        int linha = 22;
        for (int i = 0; i < placar.size(); i++) {
            String[] c = placar.get(i);
            boolean souEu = Integer.parseInt(c[1]) == meuId;
            if (i >= 5 && !souEu) continue;      // fora do top 5: so mostra a minha linha

            String nome = c.length > 11 ? c[11] : "";
            linha += 16;
            g.setColor(souEu ? new Color(30, 130, 60) : Color.BLACK);
            g.drawString((i + 1) + ". " + nome, x, linha);
            g.drawString(c[8] + " XP  " + c[7] + " ab.", x + 95, linha);
        }
    }

    // Avisos recentes ("A destruiu B") no canto superior esquerdo.
    private void desenharAvisos(Graphics2D g, ArrayList<String> avisos) {
        int linha = 20;
        for (String aviso : avisos) {
            g.setColor(new Color(0, 0, 0, 60));
            g.fillRoundRect(6, linha - 13, g.getFontMetrics().stringWidth(aviso) + 12, 18, 8, 8);
            g.setColor(Color.WHITE);
            g.drawString(aviso, 12, linha);
            linha += 22;
        }
    }

    // Barra de XP embaixo, no centro: quanto falta para o proximo nivel.
    private void desenharBarraDeXp(Graphics2D g, int xp, int nivel) {
        int largura = 300, altura = 14;
        int x = (larguraUi() - largura) / 2;
        int y = alturaUi() - altura - 10;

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

    // Cartoes no alto da tela, um por classe (clique ou tecla Z, X, C).
    private void desenharEscolhaDeClasse(Graphics2D g, boolean visivel) {
        int largura = 96, altura = 124, vao = 8;
        int x = (larguraUi() - 3 * largura - 2 * vao) / 2;
        int y = 40;

        for (int i = 0; i < cartoesClasse.length; i++) {
            cartoesClasse[i] = visivel
                    ? new Rectangle(x + i * (largura + vao), y, largura, altura) : null;
        }
        if (!visivel) return;

        g.setColor(Color.BLACK);
        escreverNoCentro(g, "Escolha sua classe", y - 8);

        String[] teclas = {"Z", "X", "C"};
        String[][] descricoes = {
            {"dois canhoes", "lado a lado"},
            {"forte e longe", "recarga lenta"},
            {"tiros rapidos", "e espalhados"}
        };
        Font normal = g.getFont();
        for (int i = 0; i < cartoesClasse.length; i++) {
            Rectangle r = cartoesClasse[i];
            int classe = Jogador.DUPLO + i;
            int meio = r.x + r.width / 2;

            g.setColor(new Color(250, 250, 250, 235));
            g.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g.setColor(new Color(30, 130, 60));
            g.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);

            // miniatura do tanque da classe, apontando para a direita
            desenharCanhoes(g, meio - 10, r.y + 34, 0, classe);
            desenharCorpo(g, meio - 10, r.y + 34, new Color(60, 170, 90));

            g.setColor(Color.BLACK);
            g.setFont(normal.deriveFont(Font.BOLD));
            escreverCentrado(g, Jogador.NOME_CLASSE[classe], meio, r.y + 70);
            g.setFont(normal.deriveFont(10f));
            escreverCentrado(g, descricoes[i][0], meio, r.y + 86);
            escreverCentrado(g, descricoes[i][1], meio, r.y + 98);
            g.setColor(new Color(30, 130, 60));
            escreverCentrado(g, "clique ou [" + teclas[i] + "]", meio, r.y + 115);
            g.setFont(normal);
        }
    }

    private void escreverCentrado(Graphics2D g, String texto, int meio, int y) {
        g.drawString(texto, meio - g.getFontMetrics().stringWidth(texto) / 2, y);
    }

    // Painel de upgrades no canto inferior esquerdo: [tecla] nome e 5 quadradinhos.
    private void desenharUpgrades(Graphics2D g, int pontosDisponiveis, int[] upgrades) {
        int x = 10;
        int y = alturaUi() - 20 - upgrades.length * 18;
        if (larguraUi() < 690) y -= 60; // janela estreita: sobe acima da barra de XP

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

            // botao +: so quando ha ponto para gastar e o atributo nao esta no maximo
            botoesUpgrade[i] = null;
            if (pontosDisponiveis > 0 && upgrades[i] < Jogador.UPGRADE_MAXIMO) {
                Rectangle r = new Rectangle(x + 116 + Jogador.UPGRADE_MAXIMO * 14, linha - 13, 16, 16);
                botoesUpgrade[i] = r;
                g.setColor(new Color(30, 130, 60));
                g.fillRoundRect(r.x, r.y, r.width, r.height, 6, 6);
                g.setColor(Color.WHITE);
                g.fillRect(r.x + 4, r.y + 7, 8, 2);
                g.fillRect(r.x + 7, r.y + 4, 2, 8);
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

    private void desenharTanque(Graphics2D g, int x, int y, double angulo, int classe,
                                int vida, int vidaMax, String nome, boolean souEu) {
        int r = Jogador.RAIO;

        desenharCanhoes(g, x, y, angulo, classe);

        // corpo: verde se for eu, laranja se for inimigo
        desenharCorpo(g, x, y, souEu ? new Color(60, 170, 90) : new Color(230, 120, 40));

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

    // Canhoes: o formato depende da classe (mesmas posicoes de Mundo.disparar).
    private void desenharCanhoes(Graphics2D g, int x, int y, double angulo, int classe) {
        int r = Jogador.RAIO;
        if (classe == Jogador.DUPLO) {
            desenharCano(g, x, y, angulo, 8, r * 1.9, 10, 10);
            desenharCano(g, x, y, angulo, -8, r * 1.9, 10, 10);
        } else if (classe == Jogador.SNIPER) {
            desenharCano(g, x, y, angulo, 0, r * 2.5, 11, 11);
        } else if (classe == Jogador.METRALHADORA) {
            desenharCano(g, x, y, angulo, 0, r * 1.8, 11, 24); // abre na ponta
        } else {
            desenharCano(g, x, y, angulo, 0, r * 1.9, 12, 12);
        }
    }

    private void desenharCorpo(Graphics2D g, int x, int y, Color cor) {
        int r = Jogador.RAIO;
        g.setColor(cor);
        g.fillOval(x - r, y - r, r * 2, r * 2);
        g.setColor(Color.DARK_GRAY);
        g.drawOval(x - r, y - r, r * 2, r * 2);
    }

    // Um cano: retangulo (ou trapezio) girado no angulo da mira.
    // lado: deslocamento para o lado (canhoes paralelos do Duplo).
    private void desenharCano(Graphics2D g, int x, int y, double angulo, double lado,
                              double comprimento, double larguraBase, double larguraPonta) {
        double frenteX = Math.cos(angulo), frenteY = Math.sin(angulo);
        double ladoX = -frenteY, ladoY = frenteX;  // perpendicular a mira
        double baseX = x + ladoX * lado, baseY = y + ladoY * lado;
        double pontaX = baseX + frenteX * comprimento, pontaY = baseY + frenteY * comprimento;

        Polygon cano = new Polygon();
        cano.addPoint((int) (baseX + ladoX * larguraBase / 2), (int) (baseY + ladoY * larguraBase / 2));
        cano.addPoint((int) (pontaX + ladoX * larguraPonta / 2), (int) (pontaY + ladoY * larguraPonta / 2));
        cano.addPoint((int) (pontaX - ladoX * larguraPonta / 2), (int) (pontaY - ladoY * larguraPonta / 2));
        cano.addPoint((int) (baseX - ladoX * larguraBase / 2), (int) (baseY - ladoY * larguraBase / 2));
        g.setColor(Color.GRAY);
        g.fillPolygon(cano);
        g.setColor(Color.DARK_GRAY);
        g.drawPolygon(cano);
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

        // Z, X, C: escolher classe (o servidor ignora se ainda nao pode)
        if (tecla == KeyEvent.VK_Z) enviar("CLASSE " + Jogador.DUPLO);
        if (tecla == KeyEvent.VK_X) enviar("CLASSE " + Jogador.SNIPER);
        if (tecla == KeyEvent.VK_C) enviar("CLASSE " + Jogador.METRALHADORA);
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

    // O servidor espera a mira em coordenadas do mapa, nao da janela.
    private void enviarMira(MouseEvent e) {
        enviar("MIRA " + (e.getX() + cameraX) + " " + (e.getY() + cameraY));
    }

    // Comando do botao que esta embaixo do mouse, ou null se nao ha nenhum.
    private String comandoEm(MouseEvent e) {
        int x = (int) (e.getX() / escalaUi());
        int y = (int) (e.getY() / escalaUi());
        for (int i = 0; i < botoesUpgrade.length; i++) {
            if (botoesUpgrade[i] != null && botoesUpgrade[i].contains(x, y)) {
                return "UPGRADE " + i;
            }
        }
        for (int i = 0; i < cartoesClasse.length; i++) {
            if (cartoesClasse[i] != null && cartoesClasse[i].contains(x, y)) {
                return "CLASSE " + (Jogador.DUPLO + i);
            }
        }
        return null;
    }

    @Override
    public void mouseMoved(MouseEvent e) {
        setCursor(Cursor.getPredefinedCursor(
                comandoEm(e) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        enviarMira(e);
    }

    @Override
    public void mouseDragged(MouseEvent e) {
        enviarMira(e);
    }

    @Override
    public void mousePressed(MouseEvent e) {
        // clique em um botao da interface nao atira
        String comando = comandoEm(e);
        enviar(comando != null ? comando : "ATIRAR 1");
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
