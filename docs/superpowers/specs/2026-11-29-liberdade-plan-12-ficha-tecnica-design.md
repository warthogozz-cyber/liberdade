# Plano 12: ficha técnica, temporada e vendas nos Projetos (design)

> **Status:** Em revisão · **Data:** 2026-11-29

**Base:** [spec do Plano 9](2026-11-24-liberdade-plan-9-extra-income-tracks-design.md) (Projetos),
[spec do Plano 10](2026-11-24-liberdade-plan-10-feira-design.md) (Feira),
[modelo de dados](../../data-model.md) (§5), [ADR-0006](../../adr/0006-money-representation.md),
PRD §7.7.

## 1. Intenção e porquê

Uma família quer vender panetones e chocotones no Natal. O mantenedor fez o estudo à mão: custo de
cada ingrediente por grama, rendimento da receita, embalagem, gás, mão de obra, preço a partir da
margem, investimento inicial dividido pelas unidades da temporada e quanto sobra em 50, 100 e 150
unidades. O ponto de equilíbrio deu cerca de 19 unidades.

Os Projetos (Plano 9) já planejam renda extra, mas não fazem essa conta:

- o produto tem só três números digitados (custo por unidade, preço e venda por mês); não existe
  receita de preparo, ingrediente nem rendimento;
- tudo é mensal; o ponto de equilíbrio usa só o custo fixo do mês, e o investimento inicial entra
  só no ROI e no payback;
- o "real × planejado" soma lançamentos por mês e não sabe que produto foi vendido.

O Plano 12 deixa a família montar o custo como o estudo montou, ver o preço sugerido, planejar uma
temporada com início e fim e registrar o que vendeu de cada produto. **Sucesso:** o caso do Natal
inteiro cabe num projeto, com os números do estudo, sem planilha.

## 2. Objetivos, não-objetivos e antiobjetivos

**Objetivos**

1. **Insumos do projeto:** lista de ingredientes, embalagens e outros custos com o preço do
   pacote. Mudou um preço, todos os produtos que usam o insumo se atualizam.
2. **Ficha técnica por produto:** linhas de insumo com quantidade, rendimento, % de perda e minutos
   de trabalho. O servidor calcula o custo da unidade.
3. **Mão de obra opcional e mostrada à parte:** valor da hora no projeto (pode ser zero); o app
   mostra a sobra "sem contar o trabalho" e "pagando o trabalho".
4. **Preço sugerido:** pela margem desejada e pela taxa média do cartão, arredondado para cima em
   R$ 0,50; a família pode usar outro preço e vê a margem dele.
5. **Temporada:** o projeto é mensal (como hoje) ou de temporada, com data de início e de fim; na
   temporada a venda planejada é da temporada inteira e o investimento é dividido pelas unidades.
6. **Registrar venda:** no projeto, escolhe produto, quantidade e preço; cria a receita no
   orçamento já ligada ao projeto e ao produto. O "real × planejado" mostra unidades vendidas por
   produto.
7. Vale para **todos os tipos** de projeto. No plano **Grátis** tudo funciona (o Grátis continua
   limitado a 1 projeto ativo).

**Não-objetivos**

- Estoque de insumos ou de produtos prontos. Compras de ingrediente continuam despesas do projeto.
- Fichas técnicas fora dos Projetos.
- Ligar o insumo ao preço da Feira de forma automática (a Feira só sugere; ver §5.6).
- Nota fiscal, MEI, impostos, cardápio público ou pedido online.

**Antiobjetivos** (falhou mesmo se funcionar)

- Um preço ou custo mudar sem a família ver o porquê.
- Um projeto que já existe mudar de números depois da atualização.
- Salvar o projeto desligar as vendas dos produtos.
- Linguagem que pressiona a vender ou a arriscar (gamificação ética), ou que pareça recomendação
  de investimento (CVM).
- Usar "receita" para receita de preparo: no app, receita é dinheiro que entra.

## 3. Restrições

- **Nomes na interface:** "Insumos", "Ficha técnica", "Rendimento", "Perda", "Mão de obra",
  "Preço sugerido", "Temporada", "Registrar venda". Nunca "receita" no sentido de preparo.
- **Dinheiro:** `numeric(19,4)` no banco, `BigDecimal` com `HALF_EVEN` nas contas, duas casas na
  resposta (ADR-0006), como o `VentureCalculator` já faz. Quantidades de insumo em
  `numeric(12,3)`.
- **Números saem do servidor.** O navegador mostra e usa o simulador que já existe
  (`useVentureSimulation`), que chama o servidor.
- **Compatibilidade:** todo projeto existente vira `MONTHLY`, sem insumos, com taxa de cartão 0 e
  mão de obra 0; seus números ficam idênticos. Produtos sem ficha continuam com custo digitado.
- **LGPD:** exportação de dados e exclusão de conta incluem insumos, fichas e os campos de venda
  dos lançamentos. Auditoria do projeto continua como `VENTURE`.
- **Offline:** "Registrar venda" usa o mesmo caminho do lançamento comum (id gerado no aparelho e
  fila offline), então funciona sem rede como qualquer lançamento.
- **Limites:** até 10 produtos por projeto (já existe), até 60 insumos por projeto, até 30 linhas
  por ficha.
- PT-BR na interface e nos documentos; inglês no código.

## 4. Abordagens consideradas

1. **Ampliar o próprio projeto (escolhida).** Insumos e fichas fazem parte do projeto e são salvos
   juntos, com a mesma `version` contra edição simultânea. O servidor calcula tudo. "Registrar
   venda" é um lançamento com dois campos a mais. Uma conta só e um lugar só; a tela de edição
   cresce, resolvido com seções.
2. **Fichas como recurso separado.** Tela e cadastro próprios; projetos leem o custo. Permitiria
   fichas fora de projetos, que ninguém pediu, ao custo de dois salvamentos, custo desatualizado
   entre eles e mais telas.
3. **Ficha como bloco JSON calculado no navegador.** Mais rápido, mas o servidor não confere nem
   calcula, haveria duas calculadoras, e exportação e auditoria pioram. Descartada porque quebra a
   regra de que os números saem do servidor.

O mantenedor escolheu a 1, entregue em três partes que funcionam sozinhas (§7).

## 5. Desenho (decidido)

### 5.1 Insumos

Tabela nova `venture_supplies`, filha de `ventures` (mesmo padrão de `workspace_id` e chave
composta do V30):

| Campo | Regra |
|---|---|
| `name` | 1 a 40 caracteres, único no projeto (sem diferenciar maiúsculas) |
| `kind` | `INGREDIENT`, `PACKAGING` ou `OTHER` |
| `unit` | `G`, `ML` ou `UN` |
| `package_quantity` | `numeric(12,3)` > 0, na unidade acima (ex.: 500 para manteiga 500 g) |
| `package_price` | `numeric(19,4)` > 0 (ex.: 29,90) |
| `position` | ordem na lista |

Custo por unidade de medida = `package_price ÷ package_quantity`, sem arredondar na conta.

Na tela, quem digita "1 kg" ou "1 L" vê o valor convertido para g ou ml (conversão só na tela).

O gás entra como `OTHER`, em `UN`, por exemplo "Gás por fornada: 1 un por R$ 2,40".

### 5.2 Ficha técnica

O produto ganha estas colunas, todas opcionais:

- `cost_mode`: `MANUAL` (como hoje, padrão) ou `RECIPE`;
- `recipe_yield`: inteiro de 1 a 10.000, quantas unidades a ficha rende;
- `loss_percent`: 0 a 50, uma casa decimal (`numeric(4,1)`), padrão 5;
- `labour_minutes`: 0 a 10.000, minutos de trabalho da ficha inteira.

Tabela nova `venture_recipe_lines`:

| Campo | Regra |
|---|---|
| `product_id` | o produto |
| `supply_id` | o insumo do mesmo projeto |
| `quantity` | `numeric(12,3)` > 0, na unidade do insumo |
| `per` | `BATCH` (a ficha inteira) ou `UNIT` (cada unidade pronta) |
| `position` | ordem |

**Contas** (num `RecipeCalculator` novo no domínio):

```
custo_linha      = quantidade × (preço_do_pacote ÷ quantidade_do_pacote)
custo_da_ficha   = Σ linhas BATCH
custo_por_unid   = Σ linhas UNIT
custo_unitário   = custo_da_ficha × (1 + perda%) ÷ rendimento + custo_por_unid
mão_de_obra_unid = valor_hora × minutos ÷ 60 ÷ rendimento
```

A perda vale só para as linhas `BATCH`. Ingrediente e gás costumam entrar por ficha; forma, saco e
fita, por unidade.

Com `RECIPE`, o servidor calcula o custo unitário ao salvar e grava em `unit_variable_cost`. O
custo gravado não inclui mão de obra. Assim exportação, real × planejado e o resto continuam lendo
a mesma coluna. Uma ficha sem linhas é recusada.

O custo é gravado com 4 casas, na escala que a coluna já tem, e as contas de margem usam esse
valor sem arredondar. Só a tela arredonda para 2 casas. *(Decisão do desenho, após a revisão.)*

O produto mantém o id ao salvar (§5.7).

### 5.3 Mão de obra, taxa do cartão e margem desejada

O projeto ganha estas colunas:

- `hourly_rate`: `numeric(19,4)` ≥ 0, padrão 0;
- `card_fee_percent`: 0 a 20, uma casa decimal, padrão 0;
- `target_margin_percent`: 0 a 90, padrão 50.

**Margem por unidade** de cada produto:

```
margem_unid          = preço × (1 − taxa%) − custo_unitário   (sem contar o trabalho)
margem_unid_trabalho = margem_unid − mão_de_obra_unid
```

Com taxa 0 e mão de obra 0 a conta é igual à de hoje, então os projetos existentes não mudam.

**A taxa é uma linha de custo à parte** (decidido pelo mantenedor). A receita planejada é o valor
cheio das vendas, e os números mostram "Taxa do cartão" = receita × taxa% como um custo separado,
ao lado do custo variável. A venda registrada (§5.5) também é o valor cheio, então real e planejado
comparam a mesma coisa. Quem quiser ver a taxa no real registra a despesa da maquininha marcada com
o projeto; ela entra como custo, como qualquer outra despesa do projeto. "Como calculamos" explica
isso.

Os números do projeto (equilíbrio, lucro, ROI e payback) usam `margem_unid`, sem contar o trabalho,
como hoje. A tela mostra também a sobra "pagando o trabalho" (total e por unidade) quando
`hourly_rate > 0`.

**Preço sugerido** (por produto, só mostrado; nunca gravado sozinho):

```
custo_base = custo_unitário + mão_de_obra_unid
sugerido   = custo_base ÷ (1 − taxa% − margem%), arredondado para cima ao múltiplo de R$ 0,50
```

Se `taxa + margem ≥ 100%`, não há sugestão e a tela explica o motivo. Um botão "Usar este preço"
copia a sugestão para o campo de preço. Ao lado do preço escolhido aparece a margem dele:
`(preço × (1 − taxa%) − custo_base) ÷ preço`.

### 5.4 Temporada

O projeto ganha estas colunas:

- `period_kind`: `MONTHLY` (padrão) ou `SEASON`;
- `season_starts_on` e `season_ends_on`: obrigatórias só em `SEASON`, com o fim no mesmo dia do
  início ou depois, e no máximo 366 dias entre elas.

Em `SEASON`:

- **Venda planejada** (`planned_units_month`): passa a ser a quantidade da temporada inteira. Na
  API o campo se chama `plannedUnits`, com o mesmo limite. Por uma versão, a API aceita também o
  nome antigo `plannedUnitsMonth` na entrada (se vierem os dois, vale `plannedUnits`), para não
  quebrar app antigo nem fila offline. *(Decisão do desenho.)*
- **Custos fixos:** os itens `FIXED_MONTHLY` são o total da temporada. A tela os chama de "Custos
  fixos da temporada".
- **Sobra da temporada:** receita − taxa do cartão − custo variável − custos fixos − investimento
  inicial. É o
  número "fica para a família" do estudo.
- **Ponto de equilíbrio:** em unidades, `(investimento + custos fixos) ÷ margem_unid`. Com vários
  produtos é ponderado pela venda planejada, como hoje. No caso do estudo dá cerca de 19.
- **Investimento por unidade:** investimento ÷ total de unidades planejadas, mostrado em cada
  produto. Com zero unidades planejadas, a tela pede a quantidade.
- **Retorno:** `ROI = sobra ÷ investimento` na temporada. O payback em meses dá lugar a "Se paga na
  unidade N" ou "Não se paga nesta temporada".
- **Atalho:** o simulador mostra os cenários de 50%, 100% e 150% da venda planejada.

A temporada só muda a leitura do plano; o status (Planejando, Ativo...) continua como hoje, e
`startedOn` não depende das datas da temporada.

**Real × planejado na temporada** (decidido pelo mantenedor): conta todos os lançamentos do projeto
desde `startedOn` até o fim da temporada (ou `closedOn`, se vier antes), incluindo o que foi
comprado antes de `season_starts_on`. O planejado aparece como total da temporada, numa linha só,
sem dividir por mês. As linhas de mês continuam mostrando o real de cada mês, com o planejado vazio.
O payback real em meses dá lugar a "Se pagou na unidade N" (pelas vendas registradas) ou "Ainda
não se pagou".

### 5.5 Registrar venda

A tabela `transactions` (módulo `ledger`) ganha duas colunas:

- `venture_product_id`: uuid nulo, com FK para `venture_products` e `ON DELETE SET NULL
  (venture_product_id)`;
- `quantity`: inteiro de 1 a 100.000, nulo.

Ao gravar, o serviço exige que venham juntas, só com `venture_id` preenchido, só em `INCOME`, e
com o produto do mesmo projeto. No banco, a regra fixa é: `quantity` só existe em `INCOME`, entre 1
e 100.000, e `venture_product_id` só existe com `venture_id`. *(Decisão do desenho, após a revisão:
uma FK só anula a própria coluna, então o banco não pode exigir as duas juntas para sempre.)*

Quando o produto some, a venda guarda a quantidade e o detalhe mostra "Venda: 3 × (produto
removido)"; no real × planejado ela passa para "Outras receitas do projeto". Quando o projeto é
apagado, `venture_id` e `venture_product_id` ficam nulos pelas FKs e a quantidade fica só como
histórico do lançamento, sem aparecer em nenhum projeto.

O formulário de lançamento comum não ganha campos novos.

**Tela "Registrar venda"** (botão no projeto, em qualquer status menos Encerrado):

- produto;
- quantidade;
- preço da unidade, já preenchido com o preço do produto e editável;
- valor total, igual a quantidade × preço e calculado sozinho;
- data, hoje por padrão;
- conta, forma de pagamento e categoria de receita: preenchidas com as escolhas da última venda
  deste projeto. Na primeira venda, a primeira conta ativa e a categoria de receita "Vendas" se
  existir, senão a primeira de receita; tudo editável. Não há configuração nova de padrão.
  *(Decisão do desenho.)*

A tela envia um lançamento `INCOME` normal pela fila offline, com `ventureId`, `ventureProductId`
e `quantity`. Fica numa operação só: ou entra o lançamento inteiro, ou nada.

O detalhe do lançamento mostra "Venda: 3 × Chocotone meio amargo". Editar o lançamento mantém os
campos de venda; quem quiser trocar o produto apaga e registra de novo.

**Real × planejado:**

- ganha "Vendas por produto": unidades vendidas, planejadas e receita, mês a mês no projeto mensal
  e na temporada inteira no de temporada;
- a receita sem produto (lançamento comum marcado com o projeto) aparece numa linha "Outras
  receitas do projeto";
- na temporada, a janela e o planejado seguem o §5.4.

### 5.6 Sugestão de preço da Feira

Ao digitar o nome de um insumo, a tela usa a busca de produtos da família que a Feira já tem. Se
encontrar, mostra "Na Feira: R$ X em <mercado>, <data>" e o botão "Usar". A busca não manda nada
novo para fora; é a API da própria família.

Usar copia o preço e, se a Feira tiver, a quantidade do pacote. Depois disso o preço é do projeto e
não muda sozinho.

A busca da Feira hoje exige o plano Família e o módulo Feira ligado. A sugestão segue essas regras:
se a chamada for recusada (plano Grátis ou módulo desligado), a dica simplesmente não aparece e o
resto da ficha funciona igual. Não se abre exceção no portão de plano nem se cria endpoint novo nos
Projetos. Se o endpoint de produtos não trouxer mercado, data ou tamanho do pacote, quem constrói
estende a resposta dele (campos a mais, sem quebrar quem já usa); o que faltar a dica omite.
*(Decisão do desenho, após a revisão.)*

### 5.7 Salvar sem desligar as vendas

Hoje `clearLines` apaga e recria os produtos a cada salvamento. Com a FK do §5.5, isso desligaria
todas as vendas.

O salvamento passa a ser por id:

- produto que veio com id é atualizado;
- produto sem id é inserido;
- produto que não veio é removido.

Insumos e linhas de ficha seguem a mesma regra. Remover um produto que tem vendas é permitido. A
tela confirma antes: "As N vendas continuam no orçamento, sem produto". Remover um insumo que alguma
ficha usa é recusado, e a tela diz quais produtos o usam.

### 5.8 Tela

A edição do projeto (`VentureForm`) ganha:

- **Período:** Mensal ou Temporada, com as datas.
- **Preço e trabalho:** valor da hora, taxa do cartão e margem desejada.
- **Insumos:** lista com tipo, pacote, preço e a sugestão da Feira.
- **Produtos:** cada produto tem a escolha "Digitar custo" ou "Usar ficha técnica". Com ficha
  aparecem as linhas (insumo, quantidade, por ficha ou por unidade), rendimento, perda e minutos.
  Embaixo ficam o custo unitário calculado, a mão de obra por unidade, o preço sugerido com "Usar
  este preço" e a margem do preço escolhido.

`FiguresPanel` e "Como calculamos" ganham as contas novas em linguagem simples. A página do projeto
ganha o botão "Registrar venda".

Esboço do produto com ficha:

```
Chocotone 250 g – meio amargo            [Usar ficha técnica ▾]
  Massa (insumos por ficha)  ... rende 4 · perda 5% · 45 min
  + Forma 250 g (por unidade) 1 un
  Custo da unidade        R$ 11,46
  Mão de obra por unidade R$  2,81
  Preço sugerido (50% + cartão 3%)  R$ 30,50  [Usar este preço]
  Seu preço R$ 29,90 → margem 49%
```

### 5.9 Modelo pronto de temporada

O catálogo ganha o modelo "Doces de Natal" (`food-christmas`, tipo Culinária, `SEASON` de 1/11 a
24/12) com:

- insumos de exemplo: farinha, manteiga, ovos, açúcar, fermento, essência, gotas de chocolate,
  forma 250 g, saco e fita;
- um produto de exemplo, "Chocotone 250 g", com ficha;
- passos curtos.

Os valores são estimativas genéricas, marcadas `is_example` como as dos outros modelos, e não
trazem nome de loja nem de pessoa.

## 6. O que fica com quem constrói

- Nomes de classes, endpoints e componentes, desde que sigam os padrões dos módulos `ventures` e
  `ledger`.
- Número exato das migrações (a próxima livre hoje é V44).
- O layout fino das seções e a microcópia, dentro dos nomes do §3.
- Onde a busca da Feira é chamada: reutilizar o endpoint de produtos da família, sem endpoint novo,
  se der.
- Testes: unitários do `RecipeCalculator` e da temporada com os números do estudo (equilíbrio em
  torno de 19 unidades com os dados de exemplo), teste do salvamento por id mantendo as vendas,
  teste de compatibilidade (projeto antigo com os mesmos números) e e2e de "Registrar venda".

## 7. Entrega

Três partes, cada uma com seu PR e funcionando sozinha:

1. **12.1:** insumos, ficha técnica, mão de obra, taxa do cartão e preço sugerido (§5.1 a §5.3,
   §5.6, §5.7 para insumos e produtos, e a parte de produtos do §5.8).
2. **12.2:** temporada e o modelo "Doces de Natal" (§5.4, §5.9).
3. **12.3:** "Registrar venda" e vendas por produto no real × planejado (§5.5).
