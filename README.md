# java-diep.io-clone

clone do jogo http://diep.io/

programa usando texnicas de concorrencia e sockets para a disciplina de PROGRAMAÇÃO CONCORRENTE E DISTRIBUÍDA

funcionalidades:


multijogador 
salas de partidas
painel de admin de visualização de threads e sockets ativos, e estatisticas do jogo

# regras

- se manter muito simples: esse é um projeto didatico de java o codigo precisa ser muito simples e claro
- preferir usar as funções ensinadas nos conteudos da disciplina
- evitar usar libs de alto nivel com soluções já prontas




arquivos da disciplina em /docs

# Como rodar (MVP)

Precisa de Java 21 ou mais novo (usa threads virtuais).

```bash
# compilar
javac -d out src/*.java

# terminal 1: servidor
java -cp out Servidor             # partidas de 3 minutos, sala completada com bots ate 3 tanques
java -cp out Servidor 60          # partidas de 60 segundos (bom para testar)
java -cp out Servidor 60 6        # 60 segundos e pelo menos 6 tanques (0 = sem bots)

# terminal 2, 3, ...: um cliente por jogador
java -cp out Cliente              # servidor na mesma maquina
java -cp out Cliente 192.168.0.10 # servidor em outra maquina da rede

# painel de admin (threads e jogadores ao vivo)
java -cp out PainelAdmin              # servidor na mesma maquina
java -cp out PainelAdmin 192.168.0.10
```

O mapa tem 1600x1200. A janela pode ser redimensionada (ou maximizada) e a camera acompanha o seu tanque.

Controles: **WASD** move, **mouse** mira, **segurar o botao** atira, **1-4** gasta pontos de upgrade (recarga, dano, velocidade, vida), **Z/X/C** escolhe a classe no nivel 5 (duplo, sniper, metralhadora).

# Como funciona

| Arquivo | O que faz |
|---|---|
| `Servidor.java` | `ServerSocket` na porta 4444; 1 thread virtual por jogador; pool agendado com o relogio do jogo (`scheduleAtFixedRate`, ~30x por segundo) e a criacao de formas (`scheduleWithFixedDelay`) |
| `Partida.java` | Tempo das partidas e intervalo com podio, com `schedule` (execucao unica) e `ScheduledFuture.cancel` |
| `Bot.java` | Tanque controlado pelo computador: uma thread de plataforma que decide a cada 100 ms (`sleep`) e para com `interrupt` |
| `Bots.java` | Completa a sala com bots: cria (`setDaemon`, `setPriority`) quando falta gente e encerra (`interrupt` + `join`) quando entra um humano |
| `ServidorAdmin.java` | Segundo `ServerSocket` (porta 4445), iterativo, que responde o estado das threads e dos jogadores ao painel |
| `PainelAdmin.java` | Janela Swing que pede o `STATUS` 1x por segundo (pool agendado), mostra threads e jogadores em tabelas e expulsa jogadores |
| `AtendeJogador.java` | `Runnable` que le os comandos de um jogador (`readUTF`) |
| `Mundo.java` | Estado do jogo (jogadores, balas e formas). Metodos `synchronized` porque varias threads mexem nele |
| `Jogador.java`, `Bala.java`, `Forma.java` | So guardam dados |
| `Cliente.java` | Conecta no servidor; thread "leitor" recebe o estado |
| `TelaJogo.java` | Janela Swing: desenha o jogo e envia teclado/mouse |

Protocolo (texto, uma mensagem por `writeUTF`):

Cliente -> servidor:

```
NOME fulano       primeira mensagem
MOVE dx dy        direcao, cada um -1, 0 ou 1
MIRA x y          posicao do mouse no mapa
ATIRAR 1 | 0      comecou / parou de atirar
UPGRADE n         gasta 1 ponto no atributo n (0 recarga, 1 dano, 2 velocidade, 3 vida)
CLASSE n          escolhe a classe n a partir do nivel 5 (1 duplo, 2 sniper, 3 metralhadora)
SAIR
```

Servidor -> cliente:

```
ID 3              resposta ao NOME
ESTADO,fase,segundos;F,...;J,...;B,...;K,...;P,...;EU,...   ~30x por segundo, itens separados por ";":
  ESTADO,fase,segundos                                 fase 0 = jogando, 1 = intervalo; tempo restante
  F,tipo,x,y,vida%                                     forma (0 quadrado, 1 triangulo, 2 pentagono)
  J,id,x,y,angulo,vida,vidaMax,pontos,xp,nivel,classe,nome    jogador
  B,x,y                                                bala
  K,texto                                              aviso recente ("A destruiu B")
  P,posicao,nome,xp,abates                             podio (so no intervalo)
  EU,pontosDeUpgrade,recarga,dano,velocidade,vida,segundosParaRenascer,destruidoPor
                                                       so para o proprio jogador
```

Protocolo do admin (porta 4445):

```
STATUS            ->  STATUS;TICK,ms;T,...;J,...
  T,nome,estado,daemon,prioridade                         thread de plataforma
  J,id,nome,endereco,thread,estadoDaThread,tipoDaThread    jogador ou bot
EXPULSAR id       ->  OK nome | ERRO motivo
```

Fora dos slides: **Swing** (janela/desenho/teclado/mouse) e **synchronized** (exclusao mutua).
