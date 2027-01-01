export interface OfficialReference {
  id: string
  title: string
  source: string
  category: string
  url: string
  description: string
}

/**
 * Date when the 7 official public URLs were reviewed.
 * Last connectivity check (curl): 5/7 returned HTTP 200 directly; Tesouro Direto and FGC returned
 * HTTP 403 WAF responses to non-browser clients (paths kept unchanged as canonical public portals).
 */
export const REFERENCES_REVIEWED_ON = '2026-12-28'

/** Curated public Brazilian portals only — no banks, brokers, or affiliate links. */
export const OFFICIAL_REFERENCES: readonly OfficialReference[] = [
  {
    id: 'bcb-cidadania',
    title: 'Banco Central do Brasil — Cidadania Financeira',
    source: 'Banco Central do Brasil',
    category: 'Orçamento e crédito',
    url: 'https://www.bcb.gov.br/cidadaniafinanceira',
    description: 'Caderno de educação financeira e materiais gratuitos do Banco Central.',
  },
  {
    id: 'bcb-calculadora',
    title: 'Banco Central do Brasil — Calculadora do Cidadão',
    source: 'Banco Central do Brasil',
    category: 'Simuladores oficiais',
    url: 'https://www3.bcb.gov.br/CALCIDADAO/',
    description: 'Ferramenta pública para conferir juros, parcelas e correção de valores.',
  },
  {
    id: 'tesouro-aprenda',
    title: 'Tesouro Direto — Aprenda a investir',
    source: 'Tesouro Direto',
    category: 'Renda fixa pública',
    url: 'https://www.tesourodireto.com.br/como-investir/aprenda-a-investir.htm',
    description: 'Conceitos e trilhas oficiais sobre títulos públicos federais.',
  },
  {
    id: 'cvm-investidor',
    title: 'CVM — Portal do Investidor',
    source: 'CVM',
    category: 'Proteção e educação',
    url: 'https://www.gov.br/investidor/pt-br',
    description: 'Guias independentes e alertas sobre golpes e produtos financeiros.',
  },
  {
    id: 'fgc',
    title: 'FGC — Fundo Garantidor de Créditos',
    source: 'FGC',
    category: 'Garantias',
    url: 'https://www.fgc.org.br/',
    description: 'Regras, limites e cobertura atualizados da garantia.',
  },
  {
    id: 'consumidor-gov',
    title: 'Consumidor.gov.br',
    source: 'Consumidor.gov.br',
    category: 'Direitos e tarifas',
    url: 'https://www.consumidor.gov.br/',
    description: 'Serviço público para orientação e reclamações sobre cobranças.',
  },
  {
    id: 'receita-ir',
    title: 'Receita Federal — Meu Imposto de Renda',
    source: 'Receita Federal',
    category: 'Impostos',
    url: 'https://www.gov.br/receitafederal/pt-br/assuntos/meu-imposto-de-renda',
    description: 'Regras oficiais de tributação e declaração de pessoa física.',
  },
]
