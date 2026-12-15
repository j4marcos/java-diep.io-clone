import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

// [CONCEITO: Sockets > Runnable por cliente + readUTF/writeUTF]
// Atende UM jogador conectado. Cada jogador ganha a sua propria thread rodando isto
// (igual ao "Servidor Concorrente" do slide de Sockets: uma classe Runnable por cliente).
//
// Esta thread so LE do socket. Quem ESCREVE o estado do jogo para o jogador
// sao as threads virtuais de envio (Mundo.enviarEstadoParaTodos).
//
// Protocolo (cliente -> servidor), uma mensagem por writeUTF:
//   NOME fulano      primeira mensagem; o servidor responde "ID n"
//   MOVE dx dy       direcao do movimento, cada um -1, 0 ou 1
//   MIRA x y         posicao do mouse na arena
//   ATIRAR 1|0       comecou / parou de atirar
//   UPGRADE n        gasta 1 ponto de upgrade no atributo n (0 a 3, ver Jogador.UP_*)
//   CLASSE n         escolhe a classe n (1 duplo, 2 sniper, 3 metralhadora)
//   SAIR             desconecta (como o "Bye" dos slides)
public class AtendeJogador implements Runnable {
    private Socket socket;
    private Mundo mundo;
    private Partida partida;
    private Bots bots;

    public AtendeJogador(Socket socket, Mundo mundo, Partida partida, Bots bots) {
        this.socket = socket;
        this.mundo = mundo;
        this.partida = partida;
        this.bots = bots;
    }

    public void run() {
        Jogador jogador = null;
        try {
            // [EXTRA: opcao TCP_NODELAY do socket (os slides mostram setSoTimeout)]
            // Desliga o algoritmo de Nagle: sem isso o TCP segura mensagens pequenas
            // esperando juntar mais dados, e o jogo parece "engasgar".
            socket.setTcpNoDelay(true);

            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());

            // 1) Primeira mensagem: o nome do jogador
            String primeira = in.readUTF();
            if (!primeira.startsWith("NOME ")) {
                return; // nao segue o protocolo: encerra
            }
            String nome = limparNome(primeira.substring(5));

            // 2) Responde com o id ANTES de entrar no mundo (assim so esta thread
            //    escreve no socket ate aqui; depois, so as threads de envio escrevem)
            int id = mundo.novoId();
            out.writeUTF("ID " + id);

            jogador = new Jogador(id, nome, out);
            jogador.thread = Thread.currentThread();
            jogador.endereco = socket.getRemoteSocketAddress().toString();
            boolean servidorEstavaVazio = mundo.adicionar(jogador);
            if (servidorEstavaVazio) {
                partida.reiniciar(); // primeiro jogador: partida comeca do zero para ele
            }
            bots.ajustar(); // entrou um humano: um bot da lugar a ele
            System.out.println("[+] " + nome + " (id " + id + ") entrou. Thread: "
                    + Thread.currentThread() + " | jogadores: " + mundo.quantidadeDeJogadores());

            // 3) Laco de comandos
            while (true) {
                String msg = in.readUTF();
                String[] partes = msg.split(" ");

                if (partes[0].equals("MOVE")) {
                    mundo.mover(jogador, Integer.parseInt(partes[1]), Integer.parseInt(partes[2]));
                } else if (partes[0].equals("MIRA")) {
                    mundo.mirar(jogador, Integer.parseInt(partes[1]), Integer.parseInt(partes[2]));
                } else if (partes[0].equals("ATIRAR")) {
                    mundo.atirar(jogador, partes[1].equals("1"));
                } else if (partes[0].equals("UPGRADE")) {
                    mundo.melhorar(jogador, Integer.parseInt(partes[1]));
                } else if (partes[0].equals("CLASSE")) {
                    mundo.escolherClasse(jogador, Integer.parseInt(partes[1]));
                } else if (partes[0].equals("SAIR")) {
                    break;
                }
            }
        } catch (IOException e) {
            // cliente fechou a janela ou a conexao caiu
        } catch (Exception e) {
            System.out.println("Mensagem invalida: " + e);
        } finally {
            // Sempre executa: tira o jogador do mundo e fecha o socket
            if (jogador != null) {
                mundo.remover(jogador);
                bots.ajustar(); // saiu um humano: um bot volta
                System.out.println("[-] " + jogador.nome + " saiu. | jogadores: "
                        + mundo.quantidadeDeJogadores());
            }
            try {
                socket.close();
            } catch (IOException e) {
                // ja estava fechado
            }
        }
    }

    // Tira os caracteres que usamos como separadores no protocolo (";" e ",")
    private static String limparNome(String nome) {
        nome = nome.replace(";", "").replace(",", "").trim();
        if (nome.isEmpty()) nome = "Anonimo";
        if (nome.length() > 12) nome = nome.substring(0, 12);
        return nome;
    }
}
