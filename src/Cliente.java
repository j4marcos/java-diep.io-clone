import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Scanner;
import javax.swing.JFrame;

// Cliente do jogo.
//
// Threads usadas:
//   - main: conecta, pede o nome e abre a janela
//   - "leitor": recebe o estado do servidor e manda a tela redesenhar
//   - thread do Swing (criada pelo proprio Java): trata teclado/mouse e desenha
//
// Como rodar: java -cp out Cliente            (servidor na mesma maquina)
//             java -cp out Cliente 192.168.0.10  (servidor em outra maquina)
public class Cliente {
    public static void main(String[] args) throws IOException {
        String host = "localhost";
        if (args.length > 0) {
            host = args[0];
        }

        Scanner teclado = new Scanner(System.in);
        System.out.print("Seu nome: ");
        String nome = teclado.nextLine();

        // [CONCEITO: Sockets > Socket cliente (igual ao HelloClient dos slides)]
        Socket socket = new Socket(host, Servidor.PORTA);
        socket.setTcpNoDelay(true); // envia cada comando na hora (ver AtendeJogador)
        DataInputStream in = new DataInputStream(socket.getInputStream());
        DataOutputStream out = new DataOutputStream(socket.getOutputStream());

        out.writeUTF("NOME " + nome);
        String resposta = in.readUTF();               // "ID 3"
        int meuId = Integer.parseInt(resposta.substring(3));
        System.out.println("Conectado! Meu id = " + meuId);

        // [EXTRA: Swing] cria a janela com o painel do jogo
        TelaJogo tela = new TelaJogo(meuId, out);
        JFrame janela = new JFrame("Arena de Tanques - " + nome);
        janela.add(tela);
        janela.pack();
        janela.setResizable(false);
        janela.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        // Ao fechar a janela, manda "SAIR" antes do programa terminar
        // (o Swing chama windowClosing antes de aplicar o EXIT_ON_CLOSE).
        janela.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                tela.avisarSaida();
            }
        });
        janela.setVisible(true);
        tela.requestFocusInWindow(); // para o teclado funcionar

        // [CONCEITO: Threads de Plataforma > Thread.ofPlatform().name(...).start]
        // Thread que fica recebendo o estado do servidor.
        Thread.ofPlatform().name("leitor").start(() -> {
            try {
                while (true) {
                    String estado = in.readUTF();
                    tela.setEstado(estado);
                    tela.repaint(); // pede ao Swing para redesenhar
                }
            } catch (IOException e) {
                System.out.println("Conexao com o servidor perdida.");
                System.exit(0);
            }
        });
    }
}
