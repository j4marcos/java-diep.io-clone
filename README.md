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
java -cp out Servidor

# terminal 2, 3, ...: um cliente por jogador
java -cp out Cliente              # servidor na mesma maquina
java -cp out Cliente 192.168.0.10 # servidor em outra maquina da rede
```

Controles: **WASD** move, **mouse** mira, **segurar o botao** atira.

# Como funciona

| Arquivo | O que faz |
|---|---|
| `Servidor.java` | `ServerSocket` na porta 4444; 1 thread virtual por jogador; relogio do jogo com `scheduleAtFixedRate` (~30x por segundo) |
| `AtendeJogador.java` | `Runnable` que le os comandos de um jogador (`readUTF`) |
| `Mundo.java` | Estado do jogo (jogadores e balas). Metodos `synchronized` porque varias threads mexem nele |
| `Jogador.java`, `Bala.java` | So guardam dados |
| `Cliente.java` | Conecta no servidor; thread "leitor" recebe o estado |
| `TelaJogo.java` | Janela Swing: desenha o jogo e envia teclado/mouse |

Protocolo (texto, uma mensagem por `writeUTF`):

```
cliente -> servidor          servidor -> cliente
NOME fulano                  ID 3
MOVE dx dy   (-1, 0, 1)      ESTADO;J,id,x,y,angulo,vida,pontos,nome;...;B,x,y;...
MIRA x y
ATIRAR 1 | 0
SAIR
```

Fora dos slides: **Swing** (janela/desenho/teclado/mouse) e **synchronized** (exclusao mutua).
