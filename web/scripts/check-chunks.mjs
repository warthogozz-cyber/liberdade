import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { gzipSync } from 'node:zlib'
import { checkBudget, composition, lazyOnly, scannerFiles } from './chunk-budget.mjs'

// The achievement sound's synthesizer loads only when a sound plays (D13). The offline database
// and Dexie load only through `openOfflineDb()` (the lazy offline database plan, 2026-11-25). The
// Feira (screens, embeds, the home section and its API client) loads only with its routes (D17);
// `register.ts` and `locationStore.ts` are left out on purpose: the app's routes and sign-out use them.
const marketsFiles = [
  'AddMarketSheet.tsx',
  'ConvertMarketSheet.tsx',
  'FeiraPage.tsx',
  'GiveLocationSheet.tsx',
  'InstagramEmbed.tsx',
  'LinksSheet.tsx',
  'LocationChooser.tsx',
  'MapEmbed.tsx',
  'MarketCardPage.tsx',
  'MarketDetailsForm.tsx',
  'MarketRow.tsx',
  'MarketPrices.tsx',
  'MarketsRoutes.tsx',
  'OsmAttribution.tsx',
  'PositionPicker.tsx',
  'receipt/ProductPicker.tsx',
  'receipt/ReceiptItemsStep.tsx',
  'receipt/ReceiptKeyStep.tsx',
  'receipt/ReceiptMarketStep.tsx',
  'receipt/ReceiptPage.tsx',
  'ThirdPartyNotice.tsx',
].map((file) => `src/features/markets/${file}`)
// The learn module (screens, catalogs, messages and its API client) loads only on demand;
// `register.ts` is left out on purpose because the app's routes import it for registration.
const learnFiles = [
  'GlossaryPage.tsx',
  'LearnHubPage.tsx',
  'LearnRoutes.tsx',
  'ReferencesPage.tsx',
  'SimulatorsHubPage.tsx',
  'TrackPage.tsx',
  'glossary/catalog.ts',
  'messages.pt-BR.ts',
  'references/catalog.ts',
  'tracks/catalog.ts',
  'simulators/AccessibleTable.tsx',
  'simulators/CashVsInstallmentsForm.tsx',
  'simulators/CompoundSimulatorForm.tsx',
  'simulators/DebtVsSaveForm.tsx',
  'simulators/PrefillBadge.tsx',
  'simulators/ReservePlannerForm.tsx',
  'simulators/SimulatorPage.tsx',
  'simulators/chartOptions.ts',
  'simulators/format.ts',
  'simulators/simUi.ts',
].map((file) => `src/features/learn/${file}`)
// The builder (Construtor) module (screens, subcomponents, TS engine, messages and API client)
// loads only on demand; `register.ts` is left out on purpose because `routes.tsx` imports it.
const builderFiles = [
  'BoardChartSection.tsx',
  'BoardPage.tsx',
  'BuilderHubPage.tsx',
  'BuilderRoutes.tsx',
  'BuilderTemplatesPage.tsx',
  'ConnectedVariablePicker.tsx',
  'FormulaEditorSheet.tsx',
  'SummariesSection.tsx',
  'TableSection.tsx',
  'VariablesSection.tsx',
  'chartOptions.ts',
  'formatFormulaError.ts',
  'messages.pt-BR.ts',
  'engine/dag.ts',
  'engine/decimal.ts',
  'engine/evaluator.ts',
  'engine/format.ts',
  'engine/lexer.ts',
  'engine/limits.ts',
  'engine/parser.ts',
  'engine/types.ts',
].map((file) => `src/features/builder/${file}`)
export const lazyOnlyFiles = [
  'src/shared/sound/synth.ts',
  'src/shared/offline/db.ts',
  'node_modules/dexie/dist/dexie.js',
  'src/shared/ui/EChart.tsx',
  ...marketsFiles,
  ...learnFiles,
  ...builderFiles,
  ...scannerFiles,
  'src/features/members/MarketHomeSection.tsx',
  'src/shared/api/markets.ts',
  'src/shared/api/learn.ts',
  'src/shared/api/builder.ts',
]

function main() {
  const dist = join(dirname(fileURLToPath(import.meta.url)), '..', 'dist')
  const manifest = JSON.parse(readFileSync(join(dist, '.vite', 'manifest.json'), 'utf8'))
  const gzipSize = (file) => gzipSync(readFileSync(join(dist, file)), { level: 9 }).length

  const { ok, rows } = checkBudget(manifest, gzipSize)
  console.table(rows)

  // What the initial load is made of (estimated gzip, split by rendered size), top 15 of each kind.
  const modulesPath = join(dist, 'chunk-modules.json')
  if (existsSync(modulesPath)) {
    const parts = composition(manifest, JSON.parse(readFileSync(modulesPath, 'utf8')), gzipSize)
    for (const kind of ['package', 'src']) {
      console.log(
        `Initial load by ${kind === 'package' ? 'node_modules package' : 'src folder'} (KB):`,
      )
      console.table(parts.filter((p) => p.kind === kind).slice(0, 15))
    }
  }
  const lazy = lazyOnly(
    manifest,
    lazyOnlyFiles,
    existsSync(modulesPath) ? JSON.parse(readFileSync(modulesPath, 'utf8')) : {},
  )
  if (!lazy.ok)
    console.error('Loaded in the first load, must be on demand: ' + lazy.offenders.join(', '))
  if (!ok) console.error('A chunk is over its budget (gzip, KB).')
  if (!ok || !lazy.ok) process.exit(1)
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main()
}
