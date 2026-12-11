import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// O estado do jogo: jogadores, balas e formas.
//
// [EXTRA: synchronized (exclusao mutua)] Este objeto e acessado por VARIAS threads ao mesmo tempo:
//   - uma thread virtual por jogador (AtendeJogador), quando chega um comando
//   - a thread do relogio do jogo (Servidor), ~30 vezes por segundo
//   - as threads virtuais de envio de estado (ver enviarEstadoParaTodos)
//   - a tarefa agendada que cria formas (ver criarForma)
//   - a Partida, quando o tempo acaba (ver comecarPartida / terminarPartida)
//   - uma thread de plataforma por bot (ver Bot e escolherAlvo)
// Todo metodo que le ou altera as listas e "synchronized": so uma thread por vez
// pode estar dentro de um desses metodos. As outras esperam a vez (exclusao mutua).
public class Mundo {
    public static final int LARGURA = 800;
    public static final int ALTURA = 600;
    public static final int TEMPO_RECARGA = 10; // ticks entre um tiro e outro
    public static final int MAX_FORMAS = 30;
    public static final int DURACAO_EVENTO = 150; // ticks que um aviso fica na tela (~5 s)
    public static final int MAX_EVENTOS = 5;
    public static final int TEMPO_RENASCER = 90;  // ticks morto antes de voltar (~3 s)

    // Um aviso curto mostrado a todos por alguns segundos ("A destruiu B").
    private static class Evento {
        String texto;
        int expiraNoTick;

        Evento(String texto, int expiraNoTick) {
            this.texto = texto;
            this.expiraNoTick = expiraNoTick;
        }
    }

    private ArrayList<Jogador> jogadores = new ArrayList<>();
    private ArrayList<Bala> balas = new ArrayList<>();
    private ArrayList<Forma> formas = new ArrayList<>();
    private ArrayList<Evento> eventos = new ArrayList<>();
    private int proximoId = 1;
    private int tick;             // quantos ticks o jogo ja rodou

    // Fase da partida (quem muda e a classe Partida, com tarefas agendadas)
    private boolean emIntervalo;      // true = partida acabou, mostrando o podio
    private long fimDaEtapa;          // hora (System.currentTimeMillis) em que a fase acaba
    private String podio = "";        // itens P do protocolo, montados no fim da partida

    private double msDoUltimoTick;    // quanto o ultimo tick demorou (para o painel)

    // Executor que cria uma thread virtual para cada envio de estado.
    private final ExecutorService envios = Executors.newVirtualThreadPerTaskExecutor();

    // ---------- chamados pelas threads dos jogadores (AtendeJogador) ----------

    public synchronized int novoId() {
        int id = proximoId;
        proximoId++;
        return id;
    }

    // Devolve true se nao havia nenhum humano (a Partida usa isso para reiniciar).
    public synchronized boolean adicionar(Jogador j) {
        boolean estavaVazio = quantidadeDeHumanos() == 0;
        renascer(j);
        jogadores.add(j);
        anunciar(j.nome + " entrou");
        return estavaVazio;
    }

    public synchronized void remover(Jogador j) {
        jogadores.remove(j);
        anunciar(j.nome + " saiu");
    }

    public synchronized void mover(Jogador j, int dx, int dy) {
        j.dx = dx;
        j.dy = dy;
    }

    public synchronized void mirar(Jogador j, int mouseX, int mouseY) {
        j.angulo = Math.atan2(mouseY - j.y, mouseX - j.x);
    }

    public synchronized void atirar(Jogador j, boolean atirando) {
        j.atirando = atirando;
    }

    // Troca a classe do tanque. So vale uma vez, a partir do NIVEL_CLASSE.
    public synchronized void escolherClasse(Jogador j, int classe) {
        if (j.classe != Jogador.BASICO) return;
        if (j.nivel < Jogador.NIVEL_CLASSE) return;
        if (classe < Jogador.DUPLO || classe > Jogador.METRALHADORA) return;
        j.classe = classe;
        anunciar(j.nome + " virou " + Jogador.NOME_CLASSE[classe]);
    }

    // Gasta 1 ponto de upgrade em um atributo (UP_RECARGA, UP_DANO, ...).
    // Ignora pedidos invalidos: sem pontos, atributo no maximo ou numero errado.
    public synchronized void melhorar(Jogador j, int atributo) {
        if (atributo < 0 || atributo >= j.upgrades.length) return;
        if (j.pontosDeUpgrade == 0) return;
        if (j.upgrades[atributo] >= Jogador.UPGRADE_MAXIMO) return;

        j.upgrades[atributo]++;
        j.pontosDeUpgrade--;
        if (atributo == Jogador.UP_VIDA) {
            j.vida += 30; // a vida maxima aumentou: o tanque ganha a diferenca
        }
    }

    public synchronized int quantidadeDeJogadores() {
        return jogadores.size();
    }

    // ---------- usados pelo painel de admin (ServidorAdmin) ----------

    public synchronized void registrarTempoDoTick(double ms) {
        msDoUltimoTick = ms;
    }

    public synchronized double tempoDoUltimoTick() {
        return msDoUltimoTick;
    }

    // Um item por jogador: J,id,nome,endereco,thread,estadoDaThread,tipoDaThread
    public synchronized String jogadoresParaAdmin() {
        String texto = "";
        for (Jogador j : jogadores) {
            Thread t = j.thread;
            texto += ";J," + j.id + "," + j.nome + "," + j.endereco + "," + t.getName()
                    + "," + t.getState() + "," + (t.isVirtual() ? "virtual" : "plataforma");
        }
        return texto;
    }

    // [CONCEITO: Threads Virtuais > interrupt acorda uma thread virtual parada em I/O de socket]
    // A thread do jogador esta parada no readUTF. Em uma thread virtual, interrupt()
    // fecha o socket e o readUTF lanca excecao; o AtendeJogador entao tira o jogador
    // do mundo normalmente (finally). Devolve o nome, ou null se nao achou um humano.
    public synchronized String expulsar(int id) {
        Jogador j = buscar(id);
        if (j == null || j.ehBot()) {
            return null;
        }
        anunciar(j.nome + " foi expulso");
        j.thread.interrupt();
        return j.nome;
    }

    public synchronized int quantidadeDeHumanos() {
        int humanos = 0;
        for (Jogador j : jogadores) {
            if (!j.ehBot()) humanos++;
        }
        return humanos;
    }

    // ---------- chamado pelas threads dos bots (Bot) ----------

    // O que o bot deve perseguir: um inimigo vivo a menos de 350 px; se nao
    // houver, a forma mais proxima. Devolve {alvoX, alvoY, botX, botY}, ou
    // null se o bot estiver destruido, a partida em intervalo ou nao houver alvo.
    // Tudo e lido dentro do lock, entao o bot ve um retrato consistente do mundo.
    public synchronized double[] escolherAlvo(Jogador bot) {
        if (emIntervalo || bot.tempoMorto > 0 || !jogadores.contains(bot)) {
            return null;
        }
        double melhorX = 0, melhorY = 0;
        double melhorDistancia = 350;
        boolean achou = false;
        for (Jogador j : jogadores) {
            double d = distancia(bot.x, bot.y, j.x, j.y);
            if (j != bot && j.tempoMorto == 0 && d < melhorDistancia) {
                melhorX = j.x;
                melhorY = j.y;
                melhorDistancia = d;
                achou = true;
            }
        }
        if (!achou) {
            melhorDistancia = Double.MAX_VALUE;
            for (Forma f : formas) {
                double d = distancia(bot.x, bot.y, f.x, f.y);
                if (d < melhorDistancia) {
                    melhorX = f.x;
                    melhorY = f.y;
                    melhorDistancia = d;
                    achou = true;
                }
            }
        }
        if (!achou) {
            return null;
        }
        return new double[] {melhorX, melhorY, bot.x, bot.y};
    }

    // ---------- chamados pela Partida (tarefas agendadas) ----------

    // Zera todo mundo (XP, nivel, upgrades, classe, abates) e limpa a arena.
    public synchronized void comecarPartida(int segundos) {
        emIntervalo = false;
        fimDaEtapa = System.currentTimeMillis() + segundos * 1000L;
        podio = "";
        balas.clear();
        formas.clear();
        for (int i = 0; i < MAX_FORMAS / 2; i++) {
            criarForma(); // metade das formas ja aparece no inicio
        }
        for (Jogador j : jogadores) {
            j.xp = 0;
            j.nivel = 1;
            j.pontos = 0;
            j.pontosDeUpgrade = 0;
            j.upgrades = new int[4];
            j.classe = Jogador.BASICO;
            renascer(j);
        }
        anunciar("Nova partida!");
    }

    // Congela o jogo e monta o podio com os 3 primeiros por XP.
    public synchronized void terminarPartida(int segundosDeIntervalo) {
        emIntervalo = true;
        fimDaEtapa = System.currentTimeMillis() + segundosDeIntervalo * 1000L;
        balas.clear();

        ArrayList<Jogador> ordem = new ArrayList<>(jogadores);
        ordem.sort((a, b) -> b.xp - a.xp);
        podio = "";
        for (int i = 0; i < ordem.size() && i < 3; i++) {
            Jogador j = ordem.get(i);
            podio += ";P," + (i + 1) + "," + j.nome + "," + j.xp + "," + j.pontos;
        }
        if (!ordem.isEmpty()) {
            anunciar(ordem.get(0).nome + " venceu a partida!");
        }
    }

    // ---------- chamado pela tarefa agendada de formas (Servidor) ----------

    // Cria uma forma em um lugar aleatorio, se a arena ainda nao estiver cheia.
    // Sorteio: 60% quadrado, 30% triangulo, 10% pentagono.
    public synchronized void criarForma() {
        if (formas.size() >= MAX_FORMAS) {
            return;
        }
        double sorteio = Math.random();
        int tipo = Forma.QUADRADO;
        if (sorteio > 0.6) tipo = Forma.TRIANGULO;
        if (sorteio > 0.9) tipo = Forma.PENTAGONO;

        int margem = Forma.RAIO[tipo];
        double x = margem + Math.random() * (LARGURA - 2 * margem);
        double y = margem + Math.random() * (ALTURA - 2 * margem);
        formas.add(new Forma(tipo, x, y));
    }

    // ---------- chamados pela thread do relogio (Servidor) ----------

    // Avanca o jogo em 1 tick: move tanques, cria tiros, move balas, verifica acertos.
    public synchronized void atualizar() {
        tick++;

        // avisos antigos saem da tela (de tras para frente para poder remover)
        for (int i = eventos.size() - 1; i >= 0; i--) {
            if (eventos.get(i).expiraNoTick <= tick) {
                eventos.remove(i);
            }
        }

        if (emIntervalo) {
            return; // partida acabou: ninguem se mexe ate a proxima comecar
        }

        for (Jogador j : jogadores) {
            // tanque destruido: so conta o tempo para renascer
            if (j.tempoMorto > 0) {
                j.tempoMorto--;
                if (j.tempoMorto == 0) {
                    renascer(j);
                }
                continue;
            }

            // movimento, sem deixar sair da arena
            j.x = limitar(j.x + j.dx * j.velocidade(), Jogador.RAIO, LARGURA - Jogador.RAIO);
            j.y = limitar(j.y + j.dy * j.velocidade(), Jogador.RAIO, ALTURA - Jogador.RAIO);

            // tiro (so se a recarga terminou)
            if (j.recarga > 0) {
                j.recarga--;
            }
            if (j.atirando && j.recarga == 0) {
                disparar(j);
                j.recarga = j.tempoRecarga();
            }
        }

        // Percorremos de tras para frente para poder remover da lista sem pular ninguem.
        for (int i = balas.size() - 1; i >= 0; i--) {
            Bala b = balas.get(i);
            b.x += b.vx;
            b.y += b.vy;
            b.tempoRestante--;

            boolean remover = b.tempoRestante <= 0
                    || b.x < 0 || b.x > LARGURA || b.y < 0 || b.y > ALTURA;

            for (Jogador j : jogadores) {
                if (remover) break;
                if (j.tempoMorto > 0) continue; // tanque destruido nao leva tiro
                if (j.id != b.donoId && distancia(b.x, b.y, j.x, j.y) < Jogador.RAIO + Bala.RAIO) {
                    j.vida -= b.dano;
                    if (j.vida <= 0) {
                        Jogador dono = buscar(b.donoId);
                        if (dono != null) {
                            dono.pontos++;
                            ganharXp(dono, 30 + j.xp / 4); // vale mais abater quem tem mais XP
                            anunciar(dono.nome + " destruiu " + j.nome);
                            j.destruidoPor = dono.nome;
                        }
                        j.vida = 0;
                        j.tempoMorto = TEMPO_RENASCER;
                    }
                    remover = true;
                }
            }

            // de tras para frente de novo: a forma destruida sai da lista
            for (int k = formas.size() - 1; k >= 0 && !remover; k--) {
                Forma f = formas.get(k);
                if (distancia(b.x, b.y, f.x, f.y) < Forma.RAIO[f.tipo] + Bala.RAIO) {
                    f.vida -= b.dano;
                    if (f.vida <= 0) {
                        Jogador dono = buscar(b.donoId);
                        if (dono != null) ganharXp(dono, Forma.XP[f.tipo]);
                        formas.remove(k);
                    }
                    remover = true;
                }
            }

            if (remover) {
                balas.remove(i);
            }
        }
    }

    // Cria as balas de um tiro, de acordo com a classe do tanque.
    private void disparar(Jogador j) {
        if (j.classe == Jogador.DUPLO) {
            // dois canhoes paralelos, 8 px para cada lado da mira; cada bala mais fraca
            double lado = j.angulo + Math.PI / 2;
            criarBala(j, j.angulo, Math.cos(lado) * 8, Math.sin(lado) * 8, j.dano() * 3 / 4,
                    Bala.VELOCIDADE, Bala.DURACAO);
            criarBala(j, j.angulo, -Math.cos(lado) * 8, -Math.sin(lado) * 8, j.dano() * 3 / 4,
                    Bala.VELOCIDADE, Bala.DURACAO);
        } else if (j.classe == Jogador.SNIPER) {
            // mais rapida, mais longe e com o dobro do dano (mas recarga dobrada)
            criarBala(j, j.angulo, 0, 0, j.dano() * 2, Bala.VELOCIDADE * 1.6, Bala.DURACAO + 10);
        } else if (j.classe == Jogador.METRALHADORA) {
            // tiro espalhado: ate 0,2 radiano para cada lado (recarga pela metade)
            double espalhar = (Math.random() - 0.5) * 0.4;
            criarBala(j, j.angulo + espalhar, 0, 0, j.dano() * 3 / 5, Bala.VELOCIDADE, Bala.DURACAO);
        } else {
            criarBala(j, j.angulo, 0, 0, j.dano(), Bala.VELOCIDADE, Bala.DURACAO);
        }
    }

    // Cria uma bala saindo da ponta do canhao (deslocX/deslocY: canhoes laterais).
    private void criarBala(Jogador j, double angulo, double deslocX, double deslocY,
                           int dano, double velocidade, int duracao) {
        double pontaX = j.x + deslocX + Math.cos(angulo) * Jogador.RAIO * 1.5;
        double pontaY = j.y + deslocY + Math.sin(angulo) * Jogador.RAIO * 1.5;
        balas.add(new Bala(pontaX, pontaY, angulo, j.id, dano, velocidade, duracao));
    }

    // Monta o texto do protocolo com o estado inteiro do jogo. Formato:
    //   ESTADO,fase,segundosRestantes;F,tipo,x,y,vida%;...
    //     ;J,id,x,y,angulo,vida,vidaMax,pontos,xp,nivel,classe,nome;...;B,x,y;...
    //     ;K,texto;...;P,posicao,nome,xp,abates;...
    // fase: 0 = jogando, 1 = intervalo (podio). Itens P so aparecem no intervalo.
    // A ordem importa: o cliente desenha na ordem recebida (formas ficam por baixo).
    public synchronized String estadoComoTexto() {
        long restante = Math.max(0, fimDaEtapa - System.currentTimeMillis());
        int segundosRestantes = (int) ((restante + 999) / 1000); // arredonda para cima
        String texto = "ESTADO," + (emIntervalo ? 1 : 0) + "," + segundosRestantes;
        for (Forma f : formas) {
            texto += ";F," + f.tipo + "," + (int) f.x + "," + (int) f.y
                    + "," + (f.vida * 100 / Forma.VIDA[f.tipo]);
        }
        for (Jogador j : jogadores) {
            texto += ";J," + j.id + "," + (int) j.x + "," + (int) j.y + "," + j.angulo
                    + "," + j.vida + "," + j.vidaMaxima() + "," + j.pontos + "," + j.xp
                    + "," + j.nivel + "," + j.classe + "," + j.nome;
        }
        for (Bala b : balas) {
            texto += ";B," + (int) b.x + "," + (int) b.y;
        }
        for (Evento e : eventos) {
            texto += ";K," + e.texto;
        }
        texto += podio;
        return texto;
    }

    // Envia o estado para todos os jogadores.
    //
    // Problema que isto resolve: writeUTF BLOQUEIA quando o buffer TCP do jogador
    // enche (cliente travado ou rede lenta). Se o relogio escrevesse direto, um
    // unico jogador lento congelaria o jogo de todo mundo.
    //
    // [CONCEITO: Threads Virtuais > newVirtualThreadPerTaskExecutor]
    // Cada envio roda em uma thread virtual nova (sao baratas: uma por tarefa).
    // O relogio so dispara os envios e segue para o proximo tick.
    //
    // Regra: no maximo UM envio em andamento por jogador. Se o anterior ainda
    // nao terminou, este quadro e descartado para ele (o proximo ja e mais novo).
    // Isso garante que duas threads nunca escrevem no mesmo socket ao mesmo tempo.
    public void enviarEstadoParaTodos() {
        ArrayList<Jogador> destinatarios = new ArrayList<>();
        ArrayList<String> mensagens = new ArrayList<>();
        // [EXTRA: synchronized (bloco)] lock curto: monta tudo dentro, envia fora.
        synchronized (this) {
            String estado = estadoComoTexto();
            for (Jogador j : jogadores) {
                if (j.ehBot()) continue; // bot nao tem socket: decide pelo escolherAlvo
                if (!j.enviando) {
                    j.enviando = true;
                    destinatarios.add(j);
                    // parte comum + dados que so o proprio jogador precisa ver
                    mensagens.add(estado + dadosParticulares(j));
                }
            }
        }
        for (int i = 0; i < destinatarios.size(); i++) {
            Jogador j = destinatarios.get(i);
            String mensagem = mensagens.get(i);
            envios.execute(() -> enviar(j, mensagem));
        }
    }

    // Item extra no fim do estado, diferente para cada jogador:
    //   EU,pontosDeUpgrade,recarga,dano,velocidade,vida,segundosParaRenascer,destruidoPor
    private String dadosParticulares(Jogador j) {
        String texto = ";EU," + j.pontosDeUpgrade;
        for (int nivelDoUpgrade : j.upgrades) {
            texto += "," + nivelDoUpgrade;
        }
        int segundosParaRenascer = (j.tempoMorto + 29) / 30; // 30 ticks por segundo
        texto += "," + segundosParaRenascer + "," + j.destruidoPor;
        return texto;
    }

    // Roda em uma thread virtual de "envios". Pode ficar bloqueada no writeUTF
    // o tempo que for: so este jogador deixa de receber quadros.
    private void enviar(Jogador j, String estado) {
        try {
            j.saida.writeUTF(estado);
        } catch (IOException e) {
            // Conexao caiu. Nao fazemos nada aqui: a thread AtendeJogador desse
            // jogador tambem vai receber erro na leitura e vai remove-lo.
        } finally {
            synchronized (this) {
                j.enviando = false;
            }
        }
    }

    // ---------- ajudantes (privados: so chamados de dentro de metodos synchronized) ----------

    // Mostra um aviso a todos. Guarda so os ultimos MAX_EVENTOS.
    // Os nomes ja vem sem ";" e "," (AtendeJogador.limparNome), entao o texto
    // nao quebra o protocolo.
    private void anunciar(String texto) {
        eventos.add(new Evento(texto, tick + DURACAO_EVENTO));
        if (eventos.size() > MAX_EVENTOS) {
            eventos.remove(0);
        }
    }

    // Soma XP e sobe de nivel quantas vezes der. Cada nivel da 1 ponto de upgrade.
    private void ganharXp(Jogador j, int quanto) {
        j.xp += quanto;
        while (j.nivel < Jogador.NIVEL_MAXIMO && j.xp >= Jogador.xpParaNivel(j.nivel + 1)) {
            j.nivel++;
            j.pontosDeUpgrade++;
        }
    }

    // Procura um jogador pelo id (pode ter saido do jogo: devolve null).
    private Jogador buscar(int id) {
        for (Jogador j : jogadores) {
            if (j.id == id) {
                return j;
            }
        }
        return null;
    }

    private void renascer(Jogador j) {
        j.x = Jogador.RAIO + Math.random() * (LARGURA - 2 * Jogador.RAIO);
        j.y = Jogador.RAIO + Math.random() * (ALTURA - 2 * Jogador.RAIO);
        j.vida = j.vidaMaxima();
        j.tempoMorto = 0;
    }

    private static double limitar(double valor, double min, double max) {
        if (valor < min) return min;
        if (valor > max) return max;
        return valor;
    }

    private static double distancia(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return Math.sqrt(dx * dx + dy * dy);
    }
}
