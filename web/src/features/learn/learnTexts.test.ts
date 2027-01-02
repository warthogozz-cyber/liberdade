import { describe, expect, it } from 'vitest'
import learningCatalogJava from '../../../../api/src/main/java/br/com/liberdadefamilia/learn/domain/LearningCatalog.java?raw'
import { LOSS } from '@/shared/help/testing/copyRules'
import { GLOSSARY_ENTRIES } from './glossary/catalog'
import { OFFICIAL_REFERENCES } from './references/catalog'
import { FGC_REVIEWED_ON, LEARN_TRACKS } from './tracks/catalog'

const ALLOWED_PROPER_NAMES = new Set([
  'FGC',
  'CDB',
  'LCI',
  'LCA',
  'CDI',
  'Selic',
  'IPCA',
  'Tesouro',
  'Direto',
  'Banco',
  'Central',
  'CVM',
  'B3',
  'Imposto',
  'Renda',
  'IR',
  'MEI',
  'CNPJ',
  'TED',
  'CET',
  'IOF',
  'Passkey',
  'PIN',
  'Consumidor',
  'Receita',
  'Federal',
  'Calculadora',
  'Cidadão',
  'Brasil',
  'Brasileiro',
  'Cidadania',
  'Financeira',
  'Portal',
  'Investidor',
  'Meu',
  'BCB',
  'Aprenda',
  'Payback',
  'ROI',
  'Tag',
  'Microempreendedor',
  'Individual',
  'Custo',
  'Efetivo',
  'Total',
  'Fundo',
  'Garantidor',
  'Créditos',
  'Certificado',
  'Depósito',
  'Bancário',
  'Letras',
  'Crédito',
  'Imobiliário',
  'Agronegócio',
  'Feira',
  'Metas',
  'Orçamento',
  'Projetos',
  'Aprender',
])

const FORBIDDEN_RECOMMENDATIONS = [
  /recomend/i,
  /melhor opção/i,
  /ideal para você/i,
  /indicamos/i,
  /garantido/i,
]

function allTexts(): string[] {
  const trackTexts = LEARN_TRACKS.flatMap((track) => [
    track.title,
    track.summary,
    ...track.lessons.flatMap((lesson) => [
      lesson.title,
      lesson.summary,
      ...lesson.paragraphs,
      ...lesson.checklist,
      ...(lesson.internalLink ? [lesson.internalLink.label] : []),
    ]),
  ])
  const referenceTexts = OFFICIAL_REFERENCES.flatMap((ref) => [
    ref.title,
    ref.category,
    ref.source,
    ref.description,
  ])
  const glossaryTexts = GLOSSARY_ENTRIES.flatMap((entry) => [entry.term, entry.definition])
  return [...trackTexts, ...referenceTexts, ...glossaryTexts]
}

function parseBackendCatalog(source: string): { slug: string; lessons: string[] }[] {
  const tracks: { slug: string; lessons: string[] }[] = []
  const blockPattern = /new Track\(\s*"([^"]+)",\s*List\.of\(([\s\S]*?)\)\)/g
  for (const match of source.matchAll(blockPattern)) {
    const slug = match[1]!
    const lessons = [...match[2]!.matchAll(/"([^"]+)"/g)].map((lessonMatch) => lessonMatch[1]!)
    tracks.push({ slug, lessons })
  }
  return tracks
}

describe('learn catalogs copy, compliance and parity', () => {
  it('learnTextsPassCvmLossFgcAndSlugParity', () => {
    const texts = allTexts()
    expect(texts.length).toBeGreaterThan(100)

    for (const text of texts) {
      const withoutFgcName = text.replace(/Fundo Garantidor de Créditos/g, 'FGC')
      for (const word of FORBIDDEN_RECOMMENDATIONS) {
        expect(withoutFgcName, `recommendation match in: ${text}`).not.toMatch(word)
      }
      expect(text, `LOSS match in: ${text}`).not.toMatch(LOSS)

      const withoutCurrencyAndUrls = text.replace(/R\$/g, '').replace(/https:\/\/\S+/g, '')
      for (const match of withoutCurrencyAndUrls.matchAll(/\p{Lu}[\p{L}\p{N}]*/gu)) {
        const before = withoutCurrencyAndUrls.slice(0, match.index).trimEnd()
        const opensSentence = before === '' || /[.!?]$/.test(before) || /[:—(]$/.test(before)
        if (!opensSentence) {
          expect(ALLOWED_PROPER_NAMES, `"${match[0]}" in: ${text}`).toContain(match[0])
        }
      }
    }
  })

  it('slugsMatchBackendLearningCatalog', () => {
    const backend = parseBackendCatalog(learningCatalogJava)
    expect(backend).toHaveLength(5)
    expect(
      LEARN_TRACKS.map((t) => ({ slug: t.slug, lessons: t.lessons.map((l) => l.slug) })),
    ).toEqual(backend)
  })

  it('acronymsExplainedOnFirstUseInFixedIncomeTrack', () => {
    const fixedIncome = LEARN_TRACKS.find((track) => track.slug === 'renda-fixa-basico')
    expect(fixedIncome).toBeDefined()
    const fields = fixedIncome!.lessons.flatMap((lesson) => [
      lesson.title,
      lesson.summary,
      ...lesson.paragraphs,
      ...lesson.checklist,
    ])
    const explanations: [string, RegExp][] = [
      ['FGC', /Fundo Garantidor de Créditos/],
      ['CDB', /Certificado de Depósito Bancário/],
      ['LCI', /Letras de Crédito Imobiliário/],
      ['LCA', /do Agronegócio/],
      ['CDI', /taxa que os bancos usam entre si/],
      ['IPCA', /inflação oficial/],
      ['Selic', /taxa básica de juros/],
    ]
    for (const [acronym, explanation] of explanations) {
      const first = fields.find((text) => new RegExp(`\\b${acronym}\\b`).test(text))
      expect(first, `first occurrence of ${acronym}`).toBeDefined()
      expect(first, `explanation for ${acronym}`).toMatch(explanation)
    }
  })

  it('fgcCitesItsReviewDate', () => {
    const [year, month, day] = FGC_REVIEWED_ON.split('-')
    const brDate = `${day}/${month}/${year}`

    const fgcLesson = LEARN_TRACKS.find((t) => t.slug === 'renda-fixa-basico')?.lessons.find(
      (l) => l.slug === 'protecao-do-fgc',
    )
    const fgcLessonText = [fgcLesson?.summary ?? '', ...(fgcLesson?.paragraphs ?? [])].join(' ')
    expect(fgcLessonText).toContain('R$ 250 mil')
    expect(fgcLessonText).toContain('R$ 1 milhão')
    expect(fgcLessonText).toContain(brDate)

    const fgcGlossary = GLOSSARY_ENTRIES.find((entry) => entry.id === 'fgc')
    expect(fgcGlossary?.definition).toContain('R$ 250 mil')
    expect(fgcGlossary?.definition).toContain('R$ 1 milhão')
    expect(fgcGlossary?.definition).toContain(brDate)
  })

  it('referencesUseHttpsAndHaveDescriptions', () => {
    expect(OFFICIAL_REFERENCES).toHaveLength(7)
    for (const ref of OFFICIAL_REFERENCES) {
      expect(ref.url).toMatch(/^https:\/\//)
      expect(ref.title.trim().length).toBeGreaterThan(0)
      expect(ref.category.trim().length).toBeGreaterThan(0)
      expect(ref.source.trim().length).toBeGreaterThan(0)
      expect(ref.description.trim().length).toBeGreaterThan(0)
    }
  })

  it('glossaryHas28UniqueEntries', () => {
    expect(GLOSSARY_ENTRIES).toHaveLength(28)
    const ids = GLOSSARY_ENTRIES.map((entry) => entry.id)
    expect(new Set(ids).size).toBe(28)
    for (const baseId of ['passkey', 'cdb', 'lci-lca', 'cdi', 'ipca', 'selic', 'fgc']) {
      expect(ids).toContain(baseId)
    }
  })
})
