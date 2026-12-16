import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;

// Painel de admin: mostra ao vivo as threads e os jogadores do servidor.
//
// Threads usadas:
//   - main: conecta e abre a janela
//   - "atualizador" (pool agendado): pede o STATUS ao servidor 1x por segundo
//   - thread do Swing: desenha a janela e trata o botao "Expulsar"
//
// Como rodar: java -cp out PainelAdmin                (servidor na mesma maquina)
//             java -cp out PainelAdmin 192.168.0.10   (servidor em outra maquina)
public class PainelAdmin extends JFrame {
    private final DataInputStream in;
    private final DataOutputStream out;

    private final JLabel resumo = new JLabel(" ");
    private final DefaultTableModel threads =
            tabela("Thread", "Estado", "Daemon", "Prioridade");
    private final DefaultTableModel jogadores =
            tabela("Id", "Nome", "Endereco", "Thread", "Estado", "Tipo");
    private final JTable tabelaDeJogadores = new JTable(jogadores);

    public PainelAdmin(Socket socket) throws IOException {
        super("Painel de admin");
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());

        JPanel tabelas = new JPanel(new GridLayout(2, 1));
        tabelas.add(comTitulo("Threads de plataforma", new JTable(threads)));
        tabelas.add(comTitulo("Jogadores e bots", tabelaDeJogadores));

        JButton expulsar = new JButton("Expulsar jogador selecionado");
        expulsar.addActionListener(e -> expulsarSelecionado());
        JButton encerrar = new JButton("Encerrar partida");
        encerrar.addActionListener(e -> encerrarPartida());
        JPanel rodape = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        rodape.add(encerrar);
        rodape.add(expulsar);

        resumo.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(resumo, BorderLayout.NORTH);
        add(tabelas, BorderLayout.CENTER);
        add(rodape, BorderLayout.SOUTH);
        // janela ocupa 70% da tela, qualquer que seja o tamanho dela
        Dimension tela = Toolkit.getDefaultToolkit().getScreenSize();
        setSize((int) (tela.width * 0.7), (int) (tela.height * 0.7));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    }

    // Manda um comando e espera a resposta do servidor.
    // synchronized: o "atualizador" e a thread do Swing (botao) usam o mesmo
    // socket; assim a resposta de um pedido nao vai parar no outro.
    private synchronized String pedir(String comando) throws IOException {
        out.writeUTF(comando);
        return in.readUTF();
    }

    // Roda na thread "atualizador", uma vez por segundo.
    private void atualizar() {
        try {
            String resposta = pedir("STATUS");
            // [EXTRA: Swing so deve ser alterado pela thread do Swing]
            // invokeLater pede para a thread do Swing rodar mostrar() assim que puder.
            SwingUtilities.invokeLater(() -> mostrar(resposta));
        } catch (IOException e) {
            System.out.println("Conexao com o servidor perdida.");
            System.exit(0);
        }
    }

    // Roda na thread do Swing, quando o botao e clicado.
    private void expulsarSelecionado() {
        int linha = tabelaDeJogadores.getSelectedRow();
        if (linha < 0) {
            JOptionPane.showMessageDialog(this, "Selecione um jogador na tabela.");
            return;
        }
        String id = (String) jogadores.getValueAt(linha, 0);
        String nome = (String) jogadores.getValueAt(linha, 1);
        int escolha = JOptionPane.showConfirmDialog(this, "Expulsar " + nome + "?",
                "Expulsar", JOptionPane.YES_NO_OPTION);
        if (escolha != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            String resposta = pedir("EXPULSAR " + id);
            if (resposta.startsWith("ERRO")) {
                JOptionPane.showMessageDialog(this, resposta.substring(5));
            }
        } catch (IOException e) {
            System.out.println("Conexao com o servidor perdida.");
            System.exit(0);
        }
    }

    // Roda na thread do Swing, quando o botao e clicado.
    private void encerrarPartida() {
        int escolha = JOptionPane.showConfirmDialog(this, "Encerrar a partida agora?",
                "Encerrar partida", JOptionPane.YES_NO_OPTION);
        if (escolha != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            String resposta = pedir("ENCERRAR");
            if (resposta.startsWith("ERRO")) {
                JOptionPane.showMessageDialog(this, resposta.substring(5));
            }
        } catch (IOException e) {
            System.out.println("Conexao com o servidor perdida.");
            System.exit(0);
        }
    }

    // STATUS;TICK,ms;T,nome,estado,daemon,prioridade;...;J,id,nome,endereco,thread,estado,tipo;...
    private void mostrar(String resposta) {
        // a tabela e refeita a cada segundo: guarda quem estava selecionado
        String idSelecionado = null;
        int selecionada = tabelaDeJogadores.getSelectedRow();
        if (selecionada >= 0) {
            idSelecionado = (String) jogadores.getValueAt(selecionada, 0);
        }

        threads.setRowCount(0);
        jogadores.setRowCount(0);
        String tick = "?";
        int virtuais = 0;

        for (String item : resposta.split(";")) {
            String[] c = item.split(",");
            if (c[0].equals("TICK")) {
                tick = c[1];
            } else if (c[0].equals("T")) {
                threads.addRow(new Object[] {c[1], c[2], c[3], c[4]});
            } else if (c[0].equals("J")) {
                jogadores.addRow(new Object[] {c[1], c[2], c[3], c[4], c[5], c[6]});
                if (c[6].equals("virtual")) virtuais++;
                if (c[1].equals(idSelecionado)) {
                    int ultima = jogadores.getRowCount() - 1;
                    tabelaDeJogadores.setRowSelectionInterval(ultima, ultima);
                }
            }
        }

        resumo.setText("Tick: " + tick + " ms    |    Threads de plataforma: " + threads.getRowCount()
                + "    |    Threads virtuais (jogadores): " + virtuais
                + "    |    Tanques: " + jogadores.getRowCount());
    }

    private static DefaultTableModel tabela(String... colunas) {
        return new DefaultTableModel(colunas, 0) {
            @Override
            public boolean isCellEditable(int linha, int coluna) {
                return false;
            }
        };
    }

    private static JScrollPane comTitulo(String titulo, JTable tabela) {
        JScrollPane rolagem = new JScrollPane(tabela);
        rolagem.setBorder(BorderFactory.createTitledBorder(titulo));
        return rolagem;
    }

    // Aumenta a fonte de todos os componentes Swing proporcionalmente a altura da tela
    // (referencia: 1080 px = escala 1). Tem que rodar antes de criar os componentes.
    private static void aplicarEscala() {
        double escala = Math.max(1.0, Toolkit.getDefaultToolkit().getScreenSize().height / 1080.0);
        // Swing nao respeita o DPI no Linux: se a escala for 1, usa pelo menos 1.25
        escala = Math.max(escala, 1.25);
        for (Object chave : java.util.Collections.list(UIManager.getDefaults().keys())) {
            Object valor = UIManager.get(chave);
            if (valor instanceof Font fonte) {
                UIManager.put(chave, fonte.deriveFont((float) (fonte.getSize2D() * escala)));
            }
        }
        UIManager.put("Table.rowHeight", (int) (18 * escala));
    }

    public static void main(String[] args) throws IOException {
        aplicarEscala();
        String host = "localhost";
        if (args.length > 0) {
            host = args[0];
        }
        Socket socket = new Socket(host, ServidorAdmin.PORTA);
        PainelAdmin painel = new PainelAdmin(socket);
        painel.setVisible(true);

        // [CONCEITO: Pool de Threads > newScheduledThreadPool + scheduleAtFixedRate]
        ScheduledExecutorService atualizador = Executors.newScheduledThreadPool(1,
                Thread.ofPlatform().name("atualizador").factory());
        atualizador.scheduleAtFixedRate(painel::atualizar, 0, 1, TimeUnit.SECONDS);
    }
}
