# Roteiro da apresentacao (2 pessoas, ~8 min)

- **Pessoa A**: Sockets e Threads Virtuais (como um jogador conversa com o servidor).
- **Pessoa B**: Pool de Threads e Threads de Plataforma (o que o servidor faz sozinho).

Na demo, A joga e B opera o painel de admin.

O professor pode perguntar qualquer parte para qualquer um, entao **os dois
estudam tudo**. A divisao vale so para quem fala.

## Antes de comecar

```bash
javac -d out src/*.java
java -cp out Servidor 60        # terminal 1: partidas de 60 s, 3 tanques no minimo
java -cp out PainelAdmin        # terminal 2 (B)
java -cp out Cliente            # terminal 3 (A)
```

Para jogar de outra maquina: `java -cp out Cliente <ip-do-servidor>` e
`java -cp out PainelAdmin <ip-do-servidor>`. Se a rede do laboratorio
bloquear as portas 4444/4445, rodem tudo na mesma maquina; o roteiro nao muda.

Deixem abertos no editor: `Servidor.java`, `AtendeJogador.java`, `Mundo.java`
(metodo `enviarEstadoParaTodos`), `Partida.java`, `Bots.java`, `Bot.java`.

## Visao geral (para o slide de abertura)

```
                 porta 4444                          porta 4445
Cliente ── Socket ──> main (accept) ──> conexao-N    PainelAdmin ── Socket ──> admin
  leitor  <── estado ── envios (virtuais)              atualizador (1x/s)
                         ^
             agendador-1/2: relogio 33 ms, formas 500 ms, partidas
             tambem no agendador: uma tarefa por bot, a cada 100 ms
```

## Falas

### 0:00 a 0:45 | A: abertura

- E um jogo de tanques em arena, multijogador em rede, servidor e cliente em Java.
- Cada conceito da disciplina aparece no codigo com um comentario
  `[CONCEITO: ...]`, e o `docs/CONCEITOS.md` aponta onde esta cada um.
- Mostrar o desenho acima: cada caixa e uma thread.

### 0:45 a 2:30 | A: Sockets e Threads Virtuais

1. `Servidor.main`: o `ServerSocket` na porta 4444 e o laco do `accept()`.
   E o **servidor concorrente** do slide de Sockets: a `main` so aceita e
   passa a conexao para outra thread.
2. `Thread.ofVirtual().name("conexao-", 1)`: uma **thread virtual por
   jogador**, com nome numerado. Ela e barata, entao podemos ter uma para
   cada conexao sem usar um pool.
3. `AtendeJogador.run`: o laco de `readUTF` e o protocolo de texto
   (`MOVE`, `MIRA`, `ATIRAR`...). Esta thread so **le**.
4. Quem **escreve** e o `Mundo.enviarEstadoParaTodos`: um envio por jogador
   em `newVirtualThreadPerTaskExecutor`. Se um cliente estiver lento, so a
   thread de envio dele fica parada, e o jogo continua para os outros.
5. Mostrar no log do servidor a linha
   `VirtualThread[#69,conexao-1]/runnable@ForkJoinPool-1-worker-3`:
   o `ForkJoinPool-1-worker-3` e a **thread portadora**.

### 2:30 a 4:00 | B: Pool de Threads

1. `Servidor.main`: `newScheduledThreadPool(2, ...)` com threads nomeadas
   `agendador-1` e `agendador-2`.
2. Relogio do jogo com `scheduleAtFixedRate` a cada 33 ms, porque precisa de
   **ritmo constante** (~30 quadros por segundo). Formas com
   `scheduleWithFixedDelay`, porque ali so importa o **intervalo** entre uma e
   outra.
3. `Partida`: o fim da partida e o inicio da proxima usam `schedule`
   (execucao unica). Nenhuma thread fica parada esperando o tempo passar.
4. O detalhe do `cancel`: `cancel(false)` nao para uma tarefa que ja
   comecou. Por isso cada etapa tem um numero, e uma tarefa atrasada ve que a
   etapa mudou e nao faz nada (`terminar` e `comecarSeAindaValer`).

### 4:00 a 5:15 | B: Pool de Threads (bots)

1. `Bots.criar`: cada bot e uma tarefa com `scheduleWithFixedDelay` a cada
   100 ms, sem thread propria.
2. `Bot.run`: uma decisao por chamada, sem laco nem `sleep`. O `try/catch`
   evita que uma excecao cancele a tarefa em silencio.
3. `Bots.encerrarUm`: `cancel(false)` impede novas execucoes e o bot sai do
   mundo.
4. Por que no pool: a decisao e curta e o bot passa quase o tempo todo
   esperando. Com 2 threads atendemos todos os bots.

### 5:15 a 7:30 | Demo (A joga, B no painel)

| Passo | Quem | O que fazer | O que falar |
|---|---|---|---|
| 1 | B | Mostrar o painel antes de A entrar | `agendador-1/2`; `admin`; `main`; na tabela de jogadores, 3 bots com tipo `tarefa` |
| 2 | A | Abrir o cliente e entrar | No painel aparece `conexao-1`, tipo `virtual`, e um bot sai (entrou humano, sai um bot) |
| 3 | B | Apontar a linha da `conexao-1` | Estado `WAITING`: a thread virtual parada no `readUTF` liberou a portadora |
| 4 | B | Apontar a linha da `main` | Estado `RUNNABLE`, mesmo parada no `accept()`: thread de plataforma parada em I/O aparece assim |
| 5 | A | Jogar um pouco: atirar, subir de nivel, apertar 1-4 | O tick no painel continua baixo (poucos ms de 33) |
| 6 | B | Selecionar o jogador de A e clicar em Expulsar | O servidor chama `interrupt()` na thread virtual; o `readUTF` lanca excecao e o `finally` tira o jogador |
| 7 | B | Mostrar o painel depois | `conexao-1` sumiu e um bot voltou; no log aparecem "foi expulso" e "saiu" |

Se sobrar tempo: esperar o fim da partida (60 s) e mostrar o podio, que vem
do `schedule` da `Partida`.

### 7:30 a 8:00 | A: fechamento

- Os dados compartilhados (`Mundo`) usam `synchronized` com **lock curto**:
  o estado e montado dentro do lock e enviado fora dele.
- Resumo: virtual para o que espera rede (uma por conexao), plataforma para
  poucas threads de controle, pool agendado para tarefas com tempo (bots
  inclusive).

## Perguntas provaveis

**Por que thread virtual para os jogadores e nao de plataforma?**
Cada jogador passa quase todo o tempo parado no `readUTF`. Uma thread virtual
parada nao ocupa thread do sistema: ela sai da portadora, que fica livre para
outra. Com plataforma, 1000 jogadores seriam 1000 threads do sistema.

**Por que os bots nao tem thread propria?**
Cada decisao e curta e o resto e espera. O agendador cuida do intervalo, e as
mesmas 2 threads atendem todos os bots. Para parar um bot basta o `cancel`,
sem `interrupt` nem `join`.

**O que e thread portadora?**
E a thread de plataforma (do `ForkJoinPool`) que executa a thread virtual
enquanto ela roda. Quando a virtual bloqueia em I/O, ela e desmontada e a
portadora pega outra.

**Por que o painel mostra `main` como RUNNABLE se ela esta parada no accept?**
Para a JVM, uma thread de plataforma bloqueada numa chamada nativa de rede
continua `RUNNABLE`. A virtual parada no `readUTF` foi desmontada e aparece
como `WAITING`.

**O que acontece se tirar o `try/catch` do relogio?**
Se uma excecao escapar, o `ScheduledExecutorService` cancela a tarefa sem
avisar e o jogo congela.

**Diferenca entre `scheduleAtFixedRate` e `scheduleWithFixedDelay`?**
Fixed rate agenda pelo inicio (a cada 33 ms, contando do inicio anterior).
Fixed delay espera o fim da execucao e depois conta o intervalo. Nos dois, a
mesma tarefa nunca roda duas vezes ao mesmo tempo.

**Por que o pool tem 2 threads?**
Para o relogio nao esperar a criacao de formas ou a troca de partida. Com 1
thread, uma tarefa demorada atrasaria todas as outras.

**`cancel()` nao basta para trocar de partida?**
Nao: se a tarefa ja comecou a rodar, `cancel(false)` nao para. Por isso o
numero da etapa: a tarefa velha ve que a etapa mudou e retorna.

**Por que `synchronized` no `Mundo`?**
Varias threads mexem na mesma lista de jogadores: conexoes, relogio, bots
(nas threads do agendador) e admin. Sem exclusao mutua, uma pode ler a lista no meio de uma alteracao
(`ConcurrentModificationException` ou dado errado).

**Por que o envio fica fora do lock?**
`writeUTF` pode bloquear se o cliente for lento. Dentro do lock, ele travaria
todas as outras threads do jogo. Alem disso, no Java 21, uma thread virtual
que bloqueia dentro de `synchronized` prende a portadora (pinning).

**Duas threads podem escrever no mesmo socket ao mesmo tempo?**
Nao. Antes de entrar no mundo, so o `AtendeJogador` escreve (o `ID`). Depois,
so as threads de envio escrevem, e a flag `enviando` garante no maximo um
envio por jogador.

**Pode dar deadlock entre `Partida` e `Mundo`?**
A ordem dos locks e sempre `Partida -> Mundo`: `Partida` chama `Mundo` com o
lock dela, e `Mundo` nunca chama `Partida`. Sem ciclo, nao ha deadlock.

**Por que o servidor de admin e iterativo?**
De proposito, para contrastar com o do jogo: ele atende um painel por vez, e
um segundo painel espera o primeiro fechar. Para um admin, isso basta.

**Para que o `synchronized` no `PainelAdmin.pedir`?**
Duas threads usam o mesmo socket: o `atualizador` (STATUS a cada 1 s) e a
thread do Swing (botao Expulsar). Sem o lock, uma poderia ler a resposta da
outra.

**Por que `invokeLater` no painel?**
O Swing nao e thread-safe: so a thread do Swing pode mexer na tela. O
`atualizador` busca os dados e entrega a atualizacao para ela.

**Como o `interrupt` expulsa um jogador?**
Interromper uma thread virtual parada em I/O de socket fecha o socket e faz o
`readUTF` lancar excecao. O `finally` do `AtendeJogador` remove o jogador e
chama `bots.ajustar()`.

## Experimentos para estudar

Facam em uma copia (ou desfacam com `git checkout -- src`):

1. Rodem `grep -rn "\[CONCEITO" src` e expliquem cada linha em voz alta.
2. Abram 3 clientes e vejam `conexao-1..3` no painel. Fechem um e vejam a
   linha sumir e um bot voltar.
3. Rodem `java -cp out Servidor 20 0` (partidas de 20 s, sem bots) e
   acompanhem as mensagens `[partida]` no log.
4. Coloquem `throw new RuntimeException()` dentro do `try` do relogio, e
   depois sem o `try/catch`. Comparem o que acontece com o jogo.
5. Troquem `Thread.ofVirtual()` por `Thread.ofPlatform()` no `Servidor`.
   O que muda no painel (tipo e estado das conexoes)?
6. Abram dois paineis ao mesmo tempo: o segundo so funciona quando o primeiro
   fecha (servidor iterativo).
