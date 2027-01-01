import { FGC_REVIEWED_ON } from '../tracks/catalog'

const [fgcYear, fgcMonth, fgcDay] = FGC_REVIEWED_ON.split('-')
const FGC_DATE_BR = `${fgcDay}/${fgcMonth}/${fgcYear}`

export interface GlossaryEntry {
  id: string
  term: string
  definition: string
}

/** 28 financial terms in plain, neutral PT-BR, aligned with HowItWorksPage and ventures texts. */
export const GLOSSARY_ENTRIES: readonly GlossaryEntry[] = [
  {
    id: 'passkey',
    term: 'Passkey',
    definition: 'Entrar com a digital, o rosto ou o PIN do aparelho, sem senha.',
  },
  {
    id: 'selic',
    term: 'Selic',
    definition: 'A taxa básica de juros do país, definida pelo Banco Central.',
  },
  {
    id: 'cdi',
    term: 'CDI',
    definition:
      'Taxa que os bancos usam entre si. Muitos investimentos rendem uma porcentagem dela.',
  },
  {
    id: 'ipca',
    term: 'IPCA',
    definition: 'Índice oficial da inflação: mostra quanto os preços subiram no período.',
  },
  {
    id: 'cdb',
    term: 'CDB',
    definition:
      'Certificado de Depósito Bancário: você aplica dinheiro no banco e recebe juros conforme o combinado.',
  },
  {
    id: 'lci-lca',
    term: 'LCI e LCA',
    definition:
      'Letras de Crédito Imobiliário e do Agronegócio: parecidas com o CDB, sem Imposto de Renda para pessoa física.',
  },
  {
    id: 'fgc',
    term: 'FGC',
    definition: `Fundo Garantidor de Créditos: protege até R$ 250 mil por pessoa e instituição ou conglomerado, com teto global de R$ 1 milhão a cada 4 anos (limite em vigor em ${FGC_DATE_BR}).`,
  },
  {
    id: 'tesouro-direto',
    term: 'Tesouro Direto',
    definition:
      'Programa do governo federal para pessoa física comprar títulos públicos pela internet.',
  },
  {
    id: 'juros-compostos',
    term: 'Juros compostos',
    definition:
      'Juros calculados sobre o valor inicial somado aos juros já acumulados nos meses anteriores.',
  },
  {
    id: 'inflacao-pessoal',
    term: 'Inflação pessoal',
    definition:
      'Quanto os preços que a própria família costuma comprar subiram, diferente da média nacional do IPCA.',
  },
  {
    id: 'rotativo-do-cartao',
    term: 'Rotativo do cartão',
    definition:
      'Crédito automático cobrado quando a fatura do cartão não é paga no valor total até o vencimento.',
  },
  {
    id: 'cheque-especial',
    term: 'Cheque especial',
    definition:
      'Limite de crédito ligado à conta corrente, usado quando o saldo fica negativo, geralmente com juros altos.',
  },
  {
    id: 'cet',
    term: 'CET',
    definition:
      'Custo Efetivo Total: junta juros, tarifas, seguros e impostos de um empréstimo para comparar o custo real.',
  },
  {
    id: 'reserva-de-emergencia',
    term: 'Reserva de emergência',
    definition:
      'Dinheiro guardado e fácil de sacar para imprevistos, como consertos ou um mês sem renda.',
  },
  {
    id: 'gasto-fixo-e-variavel',
    term: 'Gasto fixo e gasto variável',
    definition:
      'Fixos se repetem todo mês, como o aluguel. Variáveis mudam conforme o uso, como o mercado.',
  },
  {
    id: 'margem',
    term: 'Margem',
    definition: 'O que sobra de cada venda depois de descontar os custos ligados àquela unidade.',
  },
  {
    id: 'ponto-de-equilibrio',
    term: 'Ponto de equilíbrio',
    definition: 'Quantas unidades precisam ser vendidas para cobrir todos os custos, sem prejuízo.',
  },
  {
    id: 'payback',
    term: 'Payback (Retorno)',
    definition: 'Em quanto tempo o dinheiro investido em um projeto volta pelos resultados dele.',
  },
  {
    id: 'roi',
    term: 'ROI',
    definition:
      'Retorno sobre o investimento: compara o resultado obtido com o total colocado no projeto.',
  },
  {
    id: 'patrimonio-liquido',
    term: 'Patrimônio líquido',
    definition: 'Tudo o que a família tem (saldos e bens informados) menos o que deve.',
  },
  {
    id: 'liquidez',
    term: 'Liquidez',
    definition:
      'A facilidade e a velocidade para transformar uma aplicação em dinheiro disponível na conta.',
  },
  {
    id: 'imposto-regressivo',
    term: 'Imposto regressivo',
    definition:
      'Regra em que a porcentagem de Imposto de Renda sobre o rendimento diminui quanto mais tempo o dinheiro fica aplicado.',
  },
  {
    id: 'parcelamento',
    term: 'Parcelamento',
    definition: 'Divisão de uma compra em vários pagamentos mensais, com ou sem juros embutidos.',
  },
  {
    id: 'orcamento',
    term: 'Orçamento',
    definition:
      'Plano mensal de limites por categoria para acompanhar quanto entra e quanto sai da família.',
  },
  {
    id: 'mei',
    term: 'MEI',
    definition:
      'Microempreendedor Individual: formato simplificado de CNPJ para quem trabalha por conta própria dentro do limite anual legal.',
  },
  {
    id: 'ted',
    term: 'Transferência (TED)',
    definition:
      'Envio de dinheiro entre contas de bancos diferentes pelos canais tradicionais do sistema bancário.',
  },
  {
    id: 'tag',
    term: 'Tag (Etiqueta)',
    definition: 'Etiqueta livre usada para agrupar e achar gastos parecidos depois nos filtros.',
  },
  {
    id: 'risco',
    term: 'Risco',
    definition:
      'Possibilidade de o valor oscilar ou ficar abaixo do aplicado, variando conforme o tipo de aplicação.',
  },
]

/** Removes accents and lowercases text for instant client-side glossary search. */
export function normalizeSearchText(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim()
}

export function filterGlossary(
  entries: readonly GlossaryEntry[],
  query: string,
): readonly GlossaryEntry[] {
  const needle = normalizeSearchText(query)
  if (needle === '') return entries
  return entries.filter(
    (entry) =>
      normalizeSearchText(entry.term).includes(needle) ||
      normalizeSearchText(entry.definition).includes(needle),
  )
}
