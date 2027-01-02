import type { ModuleKey } from '@/shared/api'

/** Date when the FGC coverage limits cited in `renda-fixa-basico` were last checked. */
export const FGC_REVIEWED_ON = '2026-11-25'

const [fgcYear, fgcMonth, fgcDay] = FGC_REVIEWED_ON.split('-')
const FGC_DATE_BR = `${fgcDay}/${fgcMonth}/${fgcYear}`

const FGC_LIMIT = `até R$ 250 mil por pessoa e por instituição ou conglomerado, com teto global de R$ 1 milhão por pessoa a cada 4 anos (limite em vigor em ${FGC_DATE_BR})`

export interface LearnInternalLink {
  to: string
  label: string
  module?: ModuleKey
  hideForYouth?: boolean
}

export interface LearnLesson {
  slug: string
  title: string
  summary: string
  paragraphs: readonly string[]
  checklist: readonly string[]
  internalLink?: LearnInternalLink
}

export interface LearnTrack {
  slug: string
  title: string
  summary: string
  lessons: readonly LearnLesson[]
}

/**
 * The 5 structured learning tracks (5 short lessons each). Track and lesson slugs stay aligned
 * with `LearningCatalog.java` (verified in `learnTexts.test.ts`). Content is strictly educational
 * and free of product recommendations or urgency phrases.
 */
export const LEARN_TRACKS: readonly LearnTrack[] = [
  {
    slug: 'organizar-o-mes',
    title: 'Organizar o mês sem aperto',
    summary: 'Um jeito calmo de enxergar entradas, contas fixas e limites simples para a família.',
    lessons: [
      {
        slug: 'olhar-entradas-e-saidas',
        title: 'Olhar entradas e saídas',
        summary:
          'Antes de mudar qualquer hábito, observe o dinheiro que realmente passou pelo mês.',
        paragraphs: [
          'Anotar receitas e gastos por algumas semanas tira o peso de tentar lembrar tudo de cabeça. Não precisa classificar cada centavo no primeiro dia: o mais útil é enxergar o desenho geral.',
          'Some tudo o que entrou no período e compare com tudo o que saiu. Esse retrato tranquilo mostra se o mês terminou positivo, equilibrado ou acima da renda.',
        ],
        checklist: [
          'Anote as principais entradas líquidas do mês.',
          'Revise os gastos recentes sem julgamento, só para conhecer o padrão.',
          'Separe um momento curto na semana para atualizar os lançamentos.',
        ],
      },
      {
        slug: 'separar-fixos-e-variaveis',
        title: 'Separar fixos e variáveis',
        summary: 'Entenda quais contas se repetem todo mês e quais mudam conforme as escolhas.',
        paragraphs: [
          'Gastos fixos acontecem com regularidade e têm valor próximo todo mês, como moradia, escola ou internet. Saber o total deles ajuda a entender quanto da renda já está comprometido.',
          'Gastos variáveis acompanham o dia a dia, como mercado, transporte ou lazer. É neles que costumam aparecer pequenos ajustes quando a família quer dar fôlego ao mês.',
        ],
        checklist: [
          'Liste as contas fixas e a data aproximada de vencimento de cada uma.',
          'Identifique as três maiores categorias variáveis do último mês.',
          'Some os fixos e veja que fatia da renda eles ocupam.',
        ],
      },
      {
        slug: 'definir-limites-simples',
        title: 'Definir limites simples',
        summary: 'Limites por categoria funcionam como placas na estrada, não como punição.',
        paragraphs: [
          'Comece com poucas categorias — aquelas que mais variam de um mês para o outro. Um teto realista, baseado no histórico recente, é muito mais fácil de seguir do que um corte brusco.',
          'Quando o gasto se aproxima do limite escolhido, isso é apenas um sinal para olhar com atenção e decidir se vale ajustar alguma compra até o fim do mês.',
        ],
        checklist: [
          'Escolha até três categorias variáveis para definir um limite mensal.',
          'Use a média dos últimos meses como ponto de partida.',
          'Combine com quem divide as contas como acompanhar os avisos.',
        ],
        internalLink: {
          to: '/planejar/orcamento',
          label: 'Abrir Orçamento',
          module: 'planning',
          hideForYouth: true,
        },
      },
      {
        slug: 'prever-contas-do-ano',
        title: 'Prever contas do ano',
        summary: 'Despesas anuais não são imprevistos: elas costumam chegar nos mesmos meses.',
        paragraphs: [
          'Impostos anuais, material escolar, manutenção e seguros pesam mais quando chegam de surpresa. Anotar o mês em que cada uma aparece permite dividir o valor ao longo do ano.',
          'Guardar uma parte pequena por mês transforma um pagamento grande em algo previsível e mais leve para o caixa da família.',
        ],
        checklist: [
          'Escreva as despesas anuais que costumam se repetir todo ano.',
          'Divida o total estimado por doze para conhecer o valor mensal.',
          'Registre o mês de cada vencimento no seu planejamento.',
        ],
      },
      {
        slug: 'revisao-de-10-minutos',
        title: 'Revisão de 10 minutos',
        summary: 'Um ritual breve no fim do mês mantém o orçamento leve e atualizado.',
        paragraphs: [
          'Você não precisa passar horas diante de planilhas. Dez minutos bastam para conferir se os lançamentos principais entraram, ajustar um limite que ficou apertado e anotar o próximo mês.',
          'Se algum mês saiu do combinado, trate como aprendizado e siga em frente com calma.',
        ],
        checklist: [
          'Escolha um dia fixo do mês para fazer a revisão rápida.',
          'Ajuste apenas um limite que tenha parecido apertado ou folgado demais.',
          'Celebre um pequeno hábito que funcionou bem neste mês.',
        ],
      },
    ],
  },
  {
    slug: 'reserva-de-emergencia',
    title: 'Montar sua reserva de emergência',
    summary:
      'Como calcular um colchão financeiro tranquilo para imprevistos sem depender de crédito caro.',
    lessons: [
      {
        slug: 'para-que-serve',
        title: 'Para que serve a reserva',
        summary: 'Um dinheiro fácil de acessar que protege a rotina diante de imprevistos.',
        paragraphs: [
          'A reserva de emergência existe para lidar com acontecimentos inesperados: um conserto em casa, uma despesa de saúde ou um período de renda menor. Ela evita recorrer a juros altos no aperto.',
          'O papel principal dela não é buscar o maior rendimento possível, e sim oferecer segurança e acesso rápido quando a situação pedir.',
        ],
        checklist: [
          'Anote duas situações reais em que uma reserva traria mais calma.',
          'Combine que a reserva não é para compras planejadas de consumo.',
        ],
      },
      {
        slug: 'calcular-custo-essencial',
        title: 'Calcular o custo essencial',
        summary: 'O tamanho da reserva parte do que a casa precisa para funcionar bem.',
        paragraphs: [
          'Em vez de usar a renda inteira, olhe para os gastos essenciais: moradia, alimentação básica, saúde, energia, água e transporte necessário.',
          'Somar esses valores em um mês comum cria uma referência clara e realista para planejar o colchão de segurança.',
        ],
        checklist: [
          'Liste apenas as despesas essenciais de um mês típico.',
          'Revise se algum gasto sazonal precisa entrar na média mensal.',
        ],
      },
      {
        slug: 'definir-meta-de-meses',
        title: 'Definir meta de meses',
        summary: 'Quantos meses cobrir depende da estabilidade da renda e da rotina da família.',
        paragraphs: [
          'Quem tem renda mais previsível costuma mirar entre 3 e 6 meses de custo essencial. Quem trabalha por conta própria ou tem renda variável costuma preferir um horizonte maior, como 6 a 12 meses.',
          'Se o número final parecer alto, divida em degraus menores: primeiro 1 mês completo, depois 3 meses, e assim por diante.',
        ],
        checklist: [
          'Escolha uma primeira meta possível, como 1 ou 3 meses de custo essencial.',
          'Anote o valor mensal que cabe guardar sem apertar o orçamento.',
        ],
        internalLink: {
          to: '/mais/aprender/simuladores/reserve-planner',
          label: 'Abrir planejador de reserva',
        },
      },
      {
        slug: 'onde-guardar-conceitos',
        title: 'Onde guardar: conceitos',
        summary:
          'As três características principais da reserva são liquidez, estabilidade e simplicidade.',
        paragraphs: [
          'Para cumprir seu papel, a reserva precisa estar em algo com liquidez rápida (possível sacar em dias úteis ou no mesmo dia) e pouca oscilação de valor.',
          'Entender esses critérios ajuda a avaliar cada tipo de aplicação com autonomia, sempre comparando prazo de resgate, custos e regras de tributação.',
        ],
        checklist: [
          'Confira se o dinheiro reservado permite resgate rápido em dias úteis.',
          'Verifique se o valor aplicado pode oscilar abaixo do depositado.',
        ],
      },
      {
        slug: 'separar-e-manter',
        title: 'Separar e manter a reserva',
        summary: 'Deixar a reserva em uma conta separada evita misturar com os gastos da semana.',
        paragraphs: [
          'Quando o valor da reserva fica junto do saldo do dia a dia, é fácil usar sem perceber. Separá-la dá clareza visual sobre o quanto já foi construído.',
          'Sempre que precisar usar uma parte em um imprevisto real, recomponha aos poucos assim que a situação se normalizar.',
        ],
        checklist: [
          'Mantenha a reserva separada do saldo de compras do mês.',
          'Defina um aporte pequeno e constante enquanto ainda estiver montando.',
        ],
      },
    ],
  },
  {
    slug: 'economizar-na-feira',
    title: 'Economizar na feira e no mercado',
    summary:
      'Hábitos práticos para planejar compras, comparar preços por unidade e entender a própria inflação.',
    lessons: [
      {
        slug: 'lista-antes-de-sair',
        title: 'Lista antes de sair',
        summary: 'Conferir a despensa antes da compra reduz excessos e idas repetidas ao mercado.',
        paragraphs: [
          'Uma lista simples, feita olhando o que já existe na geladeira e nos armários, evita comprar itens duplicados e deixa o passeio mais objetivo.',
          'Planejar as refeições principais da semana também ajuda a estimar melhor as quantidades.',
        ],
        checklist: [
          'Olhe a despensa e a geladeira antes de montar a lista.',
          'Agrupe os itens por tipo: feira, secos, frios e limpeza.',
        ],
      },
      {
        slug: 'preco-por-unidade',
        title: 'Preço por unidade',
        summary: 'Embalagens diferentes exigem comparar o preço por quilo, litro ou unidade.',
        paragraphs: [
          'Dois pacotes podem parecer próximos no preço total, mas trazer pesos bem diferentes. Dividir o valor pela quantidade revela qual sai mais em conta por quilo ou litro.',
          'Nem sempre o pacote maior compensa: vale checar se a família vai consumir tudo dentro da validade.',
        ],
        checklist: [
          'Compare o preço por quilo ou litro em pelo menos três itens recorrentes.',
          'Observe se o tamanho da embalagem cabe no consumo real da casa.',
        ],
      },
      {
        slug: 'trocas-e-sazonalidade',
        title: 'Trocas e sazonalidade',
        summary: 'Frutas, legumes e verduras da época costumam estar mais frescos e acessíveis.',
        paragraphs: [
          'Quando um alimento está fora da safra, o preço sobe porque a oferta diminui. Trocar por um item parecido da estação ajuda a manter variedade e sabor sem pesar no bolso.',
          'Experimentar marcas alternativas para itens básicos também permite comparar qualidade e preço sem pressa.',
        ],
        checklist: [
          'Troque um item caro da semana por uma opção da estação.',
          'Anote quais substituições a família aprovou.',
        ],
      },
      {
        slug: 'comparar-sem-pressa',
        title: 'Comparar sem pressa',
        summary:
          'Nem toda ida ao mercado pede percorrer a cidade inteira: compare os itens de maior peso.',
        paragraphs: [
          'Uma cesta recorrente com poucos produtos essenciais já mostra onde cada loja costuma cobrar mais ou menos. Assim você escolhe onde faz mais sentido comprar considerando tempo e deslocamento.',
          'Guardar o histórico de preços ajuda a reconhecer uma promoção real de uma etiqueta comum.',
        ],
        checklist: [
          'Escolha cinco itens que nunca saem da sua lista para acompanhar o preço.',
          'Considere o tempo e o custo de deslocamento antes de dividir a compra.',
        ],
        internalLink: {
          to: '/mais/feira',
          label: 'Abrir Feira',
          module: 'markets',
        },
      },
      {
        slug: 'acompanhar-sua-inflacao',
        title: 'Acompanhar sua inflação',
        summary: 'A média nacional mostra o país; os preços das suas compras mostram a sua rotina.',
        paragraphs: [
          'O IPCA (inflação oficial) mede uma cesta ampla no Brasil inteiro. Já a inflação pessoal acompanha apenas os alimentos e produtos que a própria família realmente compra.',
          'Observar essa variação com calma ao longo dos meses ajuda a ajustar o orçamento de mercado com base em dados concretos.',
        ],
        checklist: [
          'Registre os preços pagos nos itens principais com regularidade.',
          'Compare a variação da sua cesta ao longo dos meses.',
        ],
      },
    ],
  },
  {
    slug: 'renda-fixa-basico',
    title: 'Primeiros passos em renda fixa',
    summary:
      'Conceitos essenciais, prazos, impostos e garantias da renda fixa, sem citar produtos.',
    lessons: [
      {
        slug: 'o-que-e-emprestar-dinheiro',
        title: 'O que é aplicar dinheiro em troca de juros',
        summary:
          'Na renda fixa, as regras de cálculo do rendimento ficam combinadas desde o início.',
        paragraphs: [
          'Quando você aplica em renda fixa, está cedendo dinheiro por um prazo a um emissor — como um banco ou o governo federal — em troca de juros conforme uma regra acordada na entrada.',
          'Entre os formatos mais comuns estão o CDB (Certificado de Depósito Bancário), a LCI (Letras de Crédito Imobiliário), a LCA (do Agronegócio) e os títulos públicos do Tesouro Direto.',
        ],
        checklist: [
          'Identifique quem emite o título: um banco ou o governo federal.',
          'Leia o prazo e a regra de rendimento antes de tomar qualquer decisão.',
        ],
      },
      {
        slug: 'prefixado-selic-cdi-ipca',
        title: 'Taxas prefixadas e pós-fixadas',
        summary: 'Cada indexador faz o valor acompanhar um tipo diferente de referência econômica.',
        paragraphs: [
          'No formato prefixado, a taxa anual é fixa desde o início: você já conhece o percentual bruto se segurar até o vencimento.',
          'No pós-fixado, o rendimento acompanha uma referência que pode mudar, como a Selic (a taxa básica de juros, definida pelo Banco Central) ou o CDI (taxa que os bancos usam entre si). Já o formato híbrido combina uma taxa fixa com o IPCA (inflação oficial).',
        ],
        checklist: [
          'Observe se a regra é fixa, acompanha juros ou acompanha a inflação.',
          'Teste a diferença entre taxa nominal e taxa acima da inflação no simulador.',
        ],
        internalLink: {
          to: '/mais/aprender/simuladores/compound',
          label: 'Abrir simulador de juros compostos',
        },
      },
      {
        slug: 'liquidez-e-prazo',
        title: 'Liquidez e prazo',
        summary:
          'Resgatar antes do vencimento pode mudar o valor recebido e o prazo de entrada na conta.',
        paragraphs: [
          'Liquidez é a facilidade para transformar uma aplicação em dinheiro disponível na conta. Alguns títulos permitem resgate diário; outros só liberam o valor no vencimento.',
          'Em títulos cujo preço oscila no mercado antes do vencimento, vender cedo pode resultar em valor menor ou maior do que o esperado pela curva inicial.',
        ],
        checklist: [
          'Confira se o resgate é diário ou somente no vencimento.',
          'Alinhe o prazo do título ao momento em que você imagina precisar do dinheiro.',
        ],
      },
      {
        slug: 'imposto-regressivo-e-taxas',
        title: 'Imposto regressivo e taxas',
        summary: 'O rendimento líquido depende de impostos e eventuais taxas de guarda ou gestão.',
        paragraphs: [
          'Em muitos títulos de renda fixa, o Imposto de Renda segue tabela regressiva sobre o rendimento: a alíquota (porcentagem de imposto) cai conforme o prazo de permanência aumenta. Resgates abaixo de 30 dias também podem ter IOF.',
          'LCI e LCA de pessoa física costumam ser isentas de Imposto de Renda conforme a regra vigente. No Tesouro Direto e em fundos, vale conferir se há taxa de custódia ou de administração.',
        ],
        checklist: [
          'Verifique se há incidência de Imposto de Renda ou isenção vigente.',
          'Confira o prazo mínimo e se existe alguma taxa de custódia.',
        ],
      },
      {
        slug: 'protecao-do-fgc',
        title: 'Proteção do Fundo Garantidor de Créditos (FGC)',
        summary: 'Conheça o que a garantia cobre, seus limites oficiais e o que fica fora dela.',
        paragraphs: [
          `O Fundo Garantidor de Créditos (FGC) protege depósitos e alguns títulos bancários, como CDB, LCI e LCA, em ${FGC_LIMIT}.`,
          'Títulos públicos do Tesouro Direto são pagos pelo governo federal e não têm cobertura do FGC. Valores acima do teto também ficam sem essa proteção, por isso vale sempre conferir as regras atualizadas no portal oficial.',
        ],
        checklist: [
          'Confira se o tipo de aplicação conta com proteção do FGC.',
          'Lembre-se de que o teto considera instituição ou conglomerado e prazo de 4 anos.',
        ],
      },
    ],
  },
  {
    slug: 'mesada-e-jovens',
    title: 'Mesada e meu primeiro dinheiro',
    summary:
      'Um guia direto e respeitoso para combinar a mesada, fazer escolhas e testar metas próprias.',
    lessons: [
      {
        slug: 'combinar-a-mesada',
        title: 'Combinar a mesada',
        summary: 'Um acordo claro sobre valor, data e o que entra na conta evita ruídos.',
        paragraphs: [
          'Conversar sobre a mesada ajuda a transformar dinheiro em assunto normal dentro de casa. Vale combinar o valor, o dia do recebimento e quais despesas ficam por conta do jovem.',
          'Quanto mais simples for o acordo, mais autonomia cada pessoa ganha para organizar as próprias escolhas ao longo do mês.',
        ],
        checklist: [
          'Defina junto com os responsáveis o valor e o dia da mesada.',
          'Anote o que já está coberto pela família e o que sai da mesada.',
        ],
      },
      {
        slug: 'querer-vs-precisar',
        title: 'Querer ou precisar',
        summary:
          'Todo mundo gosta de coisas legais; pausar um pouco ajuda a escolher o que vale mais.',
        paragraphs: [
          'Antes de comprar algo por impulso, vale fazer uma pergunta simples: vou usar isso daqui a um mês ou é só a empolgação do momento? Esperar um ou dois dias costuma clarear a decisão.',
          'Não existe problema em usar parte do dinheiro para diversão — o ponto é decidir de propósito em vez de gastar no piloto automático.',
        ],
        checklist: [
          'Escolha uma compra de vontade e espere 24 horas antes de decidir.',
          'Compare o preço dela com quantas semanas de mesada representa.',
        ],
      },
      {
        slug: 'anotar-no-seu-ritmo',
        title: 'Anotar no seu ritmo',
        summary: 'Anotar os próprios gastos mostra rápido para onde o dinheiro está indo.',
        paragraphs: [
          'Um registro rápido logo depois de pagar leva poucos segundos. No fim da semana, olhar a lista ajuda a perceber pequenos hábitos que passam despercebidos.',
          'Você não precisa mostrar cada detalhe para todo mundo se não quiser: aqui no app, o espaço de cada pessoa tem regras próprias de privacidade.',
        ],
        checklist: [
          'Registre os gastos da semana logo após cada compra.',
          'Olhe o total na sexta ou no domingo para planejar a semana seguinte.',
        ],
      },
      {
        slug: 'objetivo-pequeno',
        title: 'Objetivo pequeno',
        summary: 'Guardar para algo concreto torna o hábito muito mais interessante.',
        paragraphs: [
          'Pode ser um livro, um jogo, um passeio ou um curso. Colocar nome e valor no objetivo transforma o ato de guardar em um plano real.',
          'Acompanhar a barra de progresso avançar um pouco a cada mesada mostra como pequenas quantias somam bastante com o tempo.',
        ],
        checklist: [
          'Escolha um objetivo pequeno e anote o valor aproximado dele.',
          'Separe uma parte da próxima mesada assim que receber.',
        ],
        internalLink: {
          to: '/planejar/metas',
          label: 'Abrir Metas',
          module: 'planning',
        },
      },
      {
        slug: 'primeira-conversa-sobre-juros',
        title: 'Primeira conversa sobre juros',
        summary:
          'Entenda de um jeito simples como o tempo multiplica tanto rendimentos quanto dívidas.',
        paragraphs: [
          'Juros são o preço do dinheiro no tempo. Quando você guarda em uma aplicação que paga juros, o saldo cresce também sobre os juros que já ganhou antes — são os juros compostos.',
          'O mesmo efeito acontece ao contrário quando alguém paga atrasado ou financia algo com juros altos. Testar os números em um simulador ajuda a enxergar essa diferença sem decorar fórmulas.',
        ],
        checklist: [
          'Abra o simulador de juros compostos e teste guardar um valor pequeno por 5 anos.',
          'Compare o total colocado do bolso com o valor final simulado.',
        ],
      },
    ],
  },
]

export function findTrack(slug: string | undefined): LearnTrack | undefined {
  if (!slug) return undefined
  return LEARN_TRACKS.find((track) => track.slug === slug)
}
