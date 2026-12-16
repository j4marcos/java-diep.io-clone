import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;

// Servidor do painel de admin, na porta 4445. Roda na thread "admin".
//
// [CONCEITO: Sockets > servidor iterativo]
// O servidor do jogo e concorrente (uma thread por jogador). Este aqui atende
// um painel de cada vez, na propria thread: so existe um painel, entao nao
// precisa de mais.
//
// Protocolo (uma mensagem por writeUTF):
//   STATUS   ->  STATUS;TICK,ms;T,...;J,...
//     T,nome,estado,daemon,prioridade                       thread de plataforma
//     J,id,nome,endereco,thread,estadoDaThread,tipoDaThread  jogador ou bot
//   EXPULSAR id  ->  OK nome | ERRO motivo
//   ENCERRAR     ->  OK | ERRO motivo
public class ServidorAdmin implements Runnable {
    public static final int PORTA = 4445;

    private final Mundo mundo;
    private final Partida partida;

    public ServidorAdmin(Mundo mundo, Partida partida) {
        this.mundo = mundo;
        this.partida = partida;
    }

    public void run() {
        try (ServerSocket servidor = new ServerSocket(PORTA)) {
            System.out.println("Painel de admin na porta " + PORTA);
            while (true) {
                Socket conexao = servidor.accept();
                atender(conexao);
            }
        } catch (IOException e) {
            System.out.println("Servidor de admin parou: " + e.getMessage());
        }
    }

    private void atender(Socket conexao) {
        System.out.println("[admin] painel conectado: " + conexao.getRemoteSocketAddress());
        try (conexao) {
            DataInputStream in = new DataInputStream(conexao.getInputStream());
            DataOutputStream out = new DataOutputStream(conexao.getOutputStream());
            while (true) {
                String comando = in.readUTF();
                if (comando.equals("STATUS")) {
                    out.writeUTF(status());
                } else if (comando.startsWith("EXPULSAR ")) {
                    out.writeUTF(expulsar(comando.substring(9)));
                } else if (comando.equals("ENCERRAR")) {
                    out.writeUTF(partida.encerrar() ? "OK" : "ERRO a partida ja foi encerrada");
                } else {
                    out.writeUTF("ERRO comando desconhecido");
                }
            }
        } catch (IOException e) {
            System.out.println("[admin] painel desconectado");
        }
    }

    private String expulsar(String id) {
        try {
            String nome = mundo.expulsar(Integer.parseInt(id));
            if (nome == null) {
                return "ERRO so da para expulsar jogadores humanos conectados";
            }
            System.out.println("[admin] " + nome + " foi expulso");
            return "OK " + nome;
        } catch (NumberFormatException e) {
            return "ERRO id invalido";
        }
    }

    private String status() {
        String texto = "STATUS;TICK," + String.format("%.2f", mundo.tempoDoUltimoTick()).replace(',', '.');
        texto += threadsDePlataforma();
        texto += mundo.jogadoresParaAdmin();
        return texto;
    }

    // [CONCEITO: Threads de Plataforma > getName, getState, isDaemon, getPriority]
    // getAllStackTraces() lista as threads de plataforma vivas (as virtuais nao
    // aparecem; elas vem da lista de jogadores). Pulamos as threads internas da JVM.
    private String threadsDePlataforma() {
        ArrayList<Thread> threads = new ArrayList<>(Thread.getAllStackTraces().keySet());
        threads.sort((a, b) -> a.getName().compareTo(b.getName()));

        String texto = "";
        for (Thread t : threads) {
            if (ehDaJvm(t)) continue;
            texto += ";T," + t.getName() + "," + t.getState() + ","
                    + (t.isDaemon() ? "sim" : "nao") + "," + t.getPriority();
        }
        return texto;
    }

    private static boolean ehDaJvm(Thread t) {
        ThreadGroup grupo = t.getThreadGroup();
        if (grupo == null) return true;
        return grupo.getName().equals("system") || grupo.getName().equals("InnocuousThreadGroup");
    }
}
