# Roadmap

Plano de trabalho ate a apresentacao final. Cada item `Txx` e uma tarefa
pequena, que deve virar uma branch (ou parte de uma) e um ou mais commits
atomicos. O commit que conclui a tarefa tambem marca a caixa `[x]`.

Legenda da coluna **Conceito**: nome do slide da disciplina (pasta
`docs/slides`) que a tarefa exercita. `EXTRA` = fora dos slides.

## Convencoes

- **Branches**: `feat/...`, `fix/...`, `docs/...`, saindo da `dev`.
- **Commits**: um commit por mudanca logica, no formato
  `tipo: resumo no imperativo` (`feat`, `fix`, `refactor`, `docs`, `chore`),
  com corpo explicando o *porque*.
- **Rotulos no codigo**: todo trecho que demonstra um conceito recebe um
  comentario `// [CONCEITO: <slide> > <item>]` (ou `// [EXTRA: <item>]`).
  Assim, `grep -rn "\[CONCEITO" src` lista tudo que vai para os slides.
  O indice fica em [`CONCEITOS.md`](CONCEITOS.md).

---

## Fase 0 - Organizacao

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [x] | **T01** Roadmap (este arquivo) | - | arquivo na `dev` |
| [x] | **T02** Rotulos `[CONCEITO]` no codigo existente + `CONCEITOS.md` | todos | grep lista todos os blocos do MVP |

## Fase 1 - Rede robusta (base para o resto)

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [x] | **T03** Desligar o algoritmo de Nagle (`setTcpNoDelay`) no servidor e no cliente | Sockets | movimento sem "engasgos" na rede local |
| [x] | **T04** Saida limpa: cliente envia `SAIR` ao fechar a janela | Sockets | servidor loga a saida sem depender de `IOException` |
| [x] | **T05** Envio de estado sem bloquear o relogio: cada envio roda em uma thread virtual (`newVirtualThreadPerTaskExecutor`), no maximo um por jogador; cliente lento perde quadros em vez de travar todos | Threads Virtuais | um cliente travado nao congela o jogo dos outros |
| [x] | **T06** Threads com nome (`Thread.ofVirtual().name("conexao-", 1)`, relogio nomeado) | Threads Virtuais (`Thread.Builder`) | `Thread.currentThread()` mostra nomes legiveis nos logs |

## Fase 2 - Jogo divertido

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [x] | **T07** Formas (quadrado, triangulo, pentagono) que aparecem periodicamente e dao XP ao serem destruidas | Pool de Threads (`scheduleWithFixedDelay`) | arena nunca fica vazia |
| [x] | **T08** XP, niveis e upgrades (teclas 1-4: recarga, dano, velocidade, vida) | - | tanque fica visivelmente mais forte |
| [x] | **T09** 3 classes de tanque liberadas no nivel 5 (duplo, sniper, metralhadora) | - | escolha de classe muda o jeito de jogar |
| [x] | **T10** Placar top 5 e kill feed ("A destruiu B") | - | eventos aparecem na tela de todos |
| [x] | **T11** Partidas com tempo (3 min), contagem de renascimento e podio | Pool de Threads (`schedule`, `ScheduledFuture.cancel`) | rodada termina e reinicia sozinha |

## Fase 3 - Vitrine dos conceitos (o que vai para a demo)

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [ ] | **T12** Servidor de admin: segundo `ServerSocket` (porta 4445) que responde estatisticas (threads, sockets, tempo de tick, msgs/s) | Sockets, Threads de Plataforma (`getState`, `isAlive`) | `telnet`/cliente simples recebe os dados |
| [ ] | **T13** Painel de admin (janela Swing) que consulta o T12 periodicamente | Pool de Threads (agendamento), EXTRA Swing | painel atualiza ao vivo |
| [ ] | **T14** Expulsar jogador pelo painel (fecha o socket / `interrupt`) | Threads de Plataforma (`interrupt`) | jogador some e a thread dele termina |
| [ ] | **T15** Protocolo sem o limite de 64 KB do `writeUTF` (ou limite de entidades) | Sockets | estado com centenas de jogadores nao derruba conexoes |
| [ ] | **T16** `Enxame N`: N clientes falsos, um por thread virtual; modo `--plataforma` para comparar | Threads Virtuais (`newVirtualThreadPerTaskExecutor`) | 500 conexoes com tick estavel; numeros para o slide |
| [ ] | **T17** Descoberta de servidor por UDP broadcast ("QUEM?" -> nome, porta, jogadores) | Sockets UDP (`DatagramSocket`, `setSoTimeout`) | cliente acha o servidor sem digitar IP |
| [x] | **T18** Bots com IA simples, cada um em uma thread de plataforma; completam a sala ate N tanques e dao lugar a humanos | Threads de Plataforma (`setDaemon`, `setPriority`, `sleep`, `interrupt`, `join`) | bots jogam e encerram de forma limpa |
| [ ] | **T19** "Modo bugado": chave no painel que desliga a exclusao mutua | Introducao (condicao de corrida), EXTRA `synchronized` | erro de concorrencia reproduzivel ao vivo |
| [ ] | **T20** Encerramento limpo do servidor (`shutdown`, `awaitTermination`, `join`) | Pool de Threads, Threads de Plataforma | Ctrl+C / comando do painel fecha tudo sem travar |

## Fase 4 - Se der tempo

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [ ] | **T21** Salas: varios `Mundo`, cada um com sua tarefa no mesmo `ScheduledThreadPool(n)` | Pool de Threads | 2 partidas simultaneas no mesmo servidor |
| [ ] | **T22** Colisoes em paralelo (`invokeAll` em faixas da arena) + medicao Ts/Tc/Tp | Pool de Threads (`newFixedThreadPool`, `Callable`, `Future`) | tabela de desempenho para o slide (Exercicio IV) |
| [ ] | **T23** Arena maior que a tela, camera seguindo o jogador e minimapa | - | arena 3x maior jogavel |

## Fase 5 - Apresentacao

| | Tarefa | Conceito | Pronto quando |
|---|---|---|---|
| [ ] | **T24** Slides: um por conceito (trecho rotulado + print do painel) | todos | deck revisado pelo grupo |
| [ ] | **T25** Roteiro da demo (~8 min) e ensaio na rede do laboratorio | todos | ensaio completo sem improviso |

### Roteiro da demo (rascunho)

1. Sobe o servidor e o painel: so `main` e `relogio` aparecem.
2. Colegas entram via descoberta UDP: threads virtuais surgem no painel.
3. Jogo: formas, upgrades, kill feed.
4. `Enxame 300`: numero de threads dispara, tick continua em ~33 ms.
5. Cliente lento: mostra por que existe a thread de envio por jogador.
6. Modo bugado: o servidor quebra; desliga e explica a exclusao mutua.
7. Expulsa um jogador e encerra o servidor de forma limpa.
