# Conceitos da disciplina no codigo

Indice dos trechos que demonstram cada conceito. No codigo, cada trecho tem
um comentario-rotulo; para listar todos:

```bash
grep -rn "\[CONCEITO\|\[EXTRA" src
```

Formato do rotulo:

```java
// [CONCEITO: <slide da disciplina> > <o que e usado>]
// [EXTRA: <assunto fora dos slides>]
```

Ao criar um trecho novo que demonstra um conceito, adicione o rotulo no
codigo **e** uma linha aqui. Referencie classe/metodo, nao numero de linha
(linhas mudam a cada commit).

## Slides da disciplina

| Slide | O que e usado | Onde |
|---|---|---|
| Sockets | `ServerSocket` + `accept` (servidor concorrente) | `Servidor.main` |
| Sockets | `Runnable` por cliente, `readUTF`/`writeUTF` | `AtendeJogador` |
| Sockets | `Socket` cliente | `Cliente.main` |
| Sockets | servidor iterativo (atende um painel por vez) | `ServidorAdmin.run` |
| Threads Virtuais | `Thread.Builder` (`ofVirtual().name("conexao-", 1)`), uma thread por jogador | `Servidor.main` |
| Threads Virtuais | thread portadora visivel no log (`VirtualThread[#69,conexao-20]/runnable@ForkJoinPool-1-worker-20`) | `AtendeJogador.run` (log de entrada) |
| Threads Virtuais | `newVirtualThreadPerTaskExecutor`, uma thread por envio de estado | `Mundo.enviarEstadoParaTodos` |
| Threads de Plataforma | `Thread.ofPlatform().name(...).start` | `Cliente.main` (thread "leitor") |
| Threads de Plataforma | `new Thread(runnable, nome)`, `setDaemon`, `setPriority(MIN_PRIORITY)` | `Bots.criar` |
| Threads de Plataforma | laco com `Thread.interrupted()` + `sleep`, saida por `InterruptedException` | `Bot.run` |
| Threads de Plataforma | `interrupt` + `join(timeout)` + `isAlive` para encerrar um bot | `Bots.encerrarUm` |
| Threads de Plataforma | `getAllStackTraces`, `getState`, `isDaemon`, `getPriority` | `ServidorAdmin.threadsDePlataforma` |
| Threads Virtuais | `isVirtual`, estado de uma thread virtual parada no `readUTF` | `Mundo.jogadoresParaAdmin` |
| Threads Virtuais | `interrupt` acorda uma thread virtual parada em I/O de socket | `Mundo.expulsar` |
| Pool de Threads | `newScheduledThreadPool` com 2 threads nomeadas via `ThreadFactory` | `Servidor.main` (agendador) |
| Pool de Threads | `scheduleAtFixedRate` (ritmo constante) | `Servidor.main` (relogio do jogo) |
| Pool de Threads | `scheduleWithFixedDelay` (intervalo entre execucoes) | `Servidor.main` -> `Mundo.criarForma` |
| Pool de Threads | `schedule` (execucao unica) encadeado: fim da partida -> inicio da proxima | `Partida.comecar`, `Partida.terminar` |
| Pool de Threads | `ScheduledFuture.cancel` e por que ele nao para uma tarefa ja iniciada | `Partida.reiniciar`, `Partida.terminar` |
| Pool de Threads | `scheduleAtFixedRate` para consultar o servidor 1x por segundo | `PainelAdmin.main` |

## Extras (fora dos slides)

| Assunto | Onde |
|---|---|
| `synchronized` em metodos (exclusao mutua) | `Mundo` |
| bloco `synchronized` com lock curto | `Mundo.enviarEstadoParaTodos`, `Mundo.enviar` |
| `synchronized` entre thread "leitor" e thread do Swing | `TelaJogo.setEstado` / `getEstado` |
| Swing (janela, desenho, teclado, mouse) | `Cliente.main`, `TelaJogo` |
| `SwingUtilities.invokeLater`: so a thread do Swing altera a tela | `PainelAdmin.atualizar` |
| metodo `synchronized` para duas threads dividirem um socket (pedido + resposta) | `PainelAdmin.pedir` |
| `setTcpNoDelay` (desliga o algoritmo de Nagle) | `AtendeJogador.run`, `Cliente.main` |
