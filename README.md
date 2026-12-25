# EtereaSpawners

**Addon do [RoseStacker](https://github.com/Rosewood-Development/RoseStacker)**
(Rosewood Development): upgrades de spawner por cima dele, sem fork e
sem código do RoseStacker — só a API pública. Autor: **BrattiMc**
(Eterea). Paper 1.21.8, Java 21.

## O que faz

Clicar num spawner abre a GUI de upgrades (substitui a informativa do
RoseStacker), com estatísticas atuais e:

- **Níveis pagos com Essência**: Quantidade (+1 mob/geração por nível,
  até 10), Velocidade Mínima (200 ticks, −10/nível, piso 20, 18 níveis)
  e Velocidade Máxima (800 ticks, −40/nível, piso 60, 19 níveis).
- **Toggles pagos uma vez com Cash**: Sem IA, Silencioso e Ignorar
  Condições. Depois de comprar, o botão vira "já possui" e
  liga/desliga sem custo; desligado volta ao padrão do RoseStacker.
  Ignorar Luz saiu da venda na 1.1.0 (subconjunto de Ignorar
  Condições), atrás de `toggles.ignorar-luz.venda-habilitada: false`;
  quem já comprou mantém e liga/desliga.

Custo do nível ancora no valor do spawner na loja (tabela no `config.yml`):
`valor / divisor × fator × 2^(nível atual) × tamanho da pilha`. Pilha de 10
paga 10×, porque o upgrade vale pros 10 spawners.

Sem ativar spawner sem jogador perto — de propósito.

## Como funciona por dentro

O RoseStacker sobrescreve delay/quantidade a partir do config global
(`updateSpawnerProperties`). Os upgrades vivem em SQLite próprio
(`spawners.db`, por localização) e são **reaplicados** depois de cada update
dele: empilhar, desempilhar, carregar chunk, abrir GUI e antes de gerar.
Quantidade entra no `PreStackedSpawnerSpawnEvent`; Sem IA/Silencioso no
`PostStackedSpawnerSpawnEvent`.

Ignorar luz/condições: as `spawn-requirements` do RoseStacker são por tipo
de mob (settings compartilhado). O addon **clona** o objeto de settings
daquele spawner, filtra as condições do clone (mantendo `air`, o espaço livre do mob,
e o teto de entidades próximas; quem nascer dentro de bloco sólido é
realocado para perto do spawner, `posicao-visivel`) e troca a referência interna
só daquele `StackedSpawner`. O objeto compartilhado nunca é mutado. Se uma
versão futura do RoseStacker quebrar a técnica, o plugin avisa no console e
recusa a venda sem cobrar (fail-closed). **Nenhum fork do RoseStacker foi
necessário.**

Silk touch: upgrades vão pro item via PDC e voltam ao colocar
(configurável). Explosão/pistão/quebra sem silk limpam o registro com log.

## Pagamento

Com **EtereaEconomy** presente, ele manda: saldo pela API (fail-closed)
e débito por **comando customizável** (`pagamento.comando`), como
console. Sem ele, **Vault** é o fallback (saldo/débito pela API dele;
moeda única — `pagamento.vault.moedas` lista o que debita do mesmo
saldo, fora da lista recusa sem cobrar). `pagamento.provedor:
auto|eterea|vault` força um provedor; o console avisa qual está ativo.
Variáveis de exibição ficam no `variaveis.yml` (nome do mob/upgrade,
status, moeda/formato), gerado preenchido com append sem apagar
edições. Nos menus/mensagens, `{moeda}` é o nome da moeda do botão,
`{simbolo}` só o símbolo dela (✦/◆) e `{custo-formatado}`/
`{saldo-formatado}` o valor com símbolo; nas estatísticas valem
`{moeda-essencia}`/`{moeda-cash}` e `{simbolo-essencia}`/`{simbolo-cash}`.
Toggle comprado troca o botão pela variante `possui-ativado`/
`possui-desativado` e upgrade no teto pela `nivel-maximo` (item
completo: icone/nome/lore/glow/modelo/fonte, campo ausente herda);
sem variante no `menus.yml`, a lore padrão de já possui/máximo
entra sem custo/saldo/"clique para comprar".

## Comandos e permissões

- `/etereaspawners info` — olhando pra um spawner, mostra e abre a GUI
- `/etereaspawners reload` — recarrega configs (transacional, fail-closed)
- `/etereaspawners definir <upgrade> <nivel>` — admin
- `/etereaspawners toggle <toggle> <on|off|remover>` — admin
- `eterea.spawners.upgrade` (padrão: todos) / `eterea.spawners.admin` (op)

Sem checagem de claim/terreno nesta v1: quem tem a permissão compra em
qualquer spawner.

Placeholders: `%etereaspawners_essencia%`, `%etereaspawners_cash%` e `_formatado`.
API: `dev.eterea.spawners.api.EtereaSpawnersAPI`.

## Créditos e licenças de terceiros

- **RoseStacker** (Esophose / Rosewood Development) — licença própria:
  permite usar, modificar e mesclar, mas **exclui** publicar, redistribuir,
  sublicenciar e vender cópias. Este addon não contém código do RoseStacker
  (só usa a API pública), por isso pode ser publicado como addon.
- EtereaEconomy, Vault e PlaceholderAPI são softdepends opcionais.

## Build

`./gradlew build` (Temurin 21). RoseStacker é `compileOnly` do repositório
Maven da Rosewood; em runtime é softdepend.
