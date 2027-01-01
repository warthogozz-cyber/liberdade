import type { Page } from '@playwright/test'
import {
  createFamily,
  expect,
  money,
  newUser,
  notices,
  recordExpense,
  setModules,
  signInWithGoogle,
  test,
  typeAmount,
  waitForOfflineReady,
  waitForQueueToEmpty,
} from './support.ts'

const DISCLAIMER = 'Conteúdo educativo. Não é recomendação de investimento.'
const SIMULATOR_NOTE =
  'Simulação com taxa constante, sem imposto de renda nem taxas. Não é promessa de rendimento.'
const TEMPLATE_NAME = 'Doces por encomenda'

/** A new family with every module on, signed in. */
async function signInWithModules(page: Page): Promise<void> {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)
}

/** The way a person gets there: Mais, Projetos, Começar, the Culinária track, then create. */
async function createFoodVenture(page: Page): Promise<void> {
  await page.goto('/mais')
  await page.getByRole('link', { name: 'Projetos', exact: true }).click()
  await expect(page).toHaveURL('/mais/projetos')
  await expect(page.getByRole('heading', { level: 1, name: 'Projetos' })).toBeVisible()
  await page.getByRole('link', { name: 'Começar um projeto' }).click()
  await expect(page).toHaveURL('/mais/projetos/comecar')
  await page.getByRole('button', { name: /^Culinária/ }).click()
  await page.getByRole('button', { name: TEMPLATE_NAME, exact: true }).click()

  const sheet = page.getByRole('dialog', { name: 'Começar com o modelo' })
  await expect(sheet.getByLabel('Nome do projeto')).toHaveValue(TEMPLATE_NAME)
  await sheet.getByRole('button', { name: 'Criar projeto' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Editar projeto' })).toBeVisible()
}

test('createFromTemplateAndSeeThePrd: the model fills the form with example stamps and the preview', async ({
  page,
}) => {
  await signInWithModules(page)
  await createFoodVenture(page)

  // The three initial items, the four fixed costs and the product all come from the model.
  await expect(page.getByText('exemplo: ajuste para a sua realidade')).toHaveCount(8)
  await expect(page.getByText(/Itens com o selo exemplo vêm do modelo/)).toBeVisible()
  await expect(page.getByLabel('Nome do projeto')).toHaveValue(TEMPLATE_NAME)

  const preview = page.getByRole('region', { name: 'Prévia das contas' })
  await expect(preview.getByText('2,70')).toBeVisible()
  await expect(preview).toContainText('60,0%')
  await expect(preview).toContainText('100 unidades')
  await expect(preview).toContainText(money('450,00'))
  await expect(preview).toContainText(money('540,00'))
  await expect(preview).toContainText('2 meses')
  await expect(preview).toContainText('710,0%')
  await expect(
    preview.getByText('Com os números que você digitou. Não é promessa de resultado.'),
  ).toBeVisible()
})

test('editingUpdatesThePreview: a new price changes the preview before saving, and the screen after', async ({
  page,
}) => {
  await signInWithModules(page)
  await createFoodVenture(page)

  const preview = page.getByRole('region', { name: 'Prévia das contas' })
  await expect(preview).toContainText(money('540,00'))

  await page.getByLabel('Preço de venda (R$)').fill('5,00')
  // The preview waits a moment after the last change, then asks the API: nothing is saved yet.
  await expect(preview).toContainText('3,20')
  await expect(preview).not.toContainText('2,70')
  await expect(page).toHaveURL(/\/editar$/)

  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+$/)
  await expect(page.getByRole('heading', { level: 1, name: TEMPLATE_NAME })).toBeVisible()
  await expect(page.getByRole('region', { name: 'Prévia das contas' })).toContainText('3,20')
  await expect(page.getByRole('region', { name: 'Produtos' })).toContainText(money('5,00'))
})

test('stepsAndStatus: tick a step, start selling, close: the project moves to Encerrados', async ({
  page,
}) => {
  await signInWithModules(page)
  await createFoodVenture(page)
  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name: TEMPLATE_NAME })).toBeVisible()

  const step = page.getByRole('checkbox', {
    name: 'Teste a receita e anote o custo de cada unidade',
  })
  await expect(step).not.toBeChecked()
  await step.click()
  await expect(step).toBeChecked()

  await page.getByRole('button', { name: 'Mudar o status' }).click()
  const sheet = page.getByRole('dialog', { name: 'Status do projeto' })
  await sheet.getByRole('button', { name: 'Começar a vender', exact: true }).click()
  await sheet.getByRole('button', { name: 'Confirmar' }).click()
  await expect(sheet).toBeHidden()
  await expect(page.getByText('Em andamento', { exact: true })).toBeVisible()

  await page.getByRole('button', { name: 'Mudar o status' }).click()
  await sheet.getByRole('button', { name: 'Encerrar', exact: true }).click()
  await sheet.getByRole('button', { name: 'Confirmar' }).click()
  await expect(sheet).toBeHidden()
  await expect(page.getByText('Encerrado', { exact: true })).toBeVisible()

  await page.goto('/mais/projetos')
  const closed = page.getByText('Encerrados (1)')
  await expect(closed).toBeVisible()
  // The group starts folded: its project shows once the person opens it.
  await closed.click()
  await expect(page.getByRole('link', { name: new RegExp(TEMPLATE_NAME) })).toBeVisible()
})

test('investmentsTrack: the texts and the simulator both carry the notice, and a scenario simulates', async ({
  page,
}) => {
  await signInWithModules(page)
  // Right after the modules change, a fresh load can still read the old modules from the cache
  // and bounce: load again until the start screen holds with its tracks.
  await expect(async () => {
    await page.goto('/mais/projetos/comecar')
    await expect(page.getByRole('link', { name: /^Investimentos/ })).toBeVisible({ timeout: 3_000 })
    await expect(page).toHaveURL(/\/mais\/projetos\/comecar$/)
  }).toPass({ timeout: 45_000 })
  await page.getByRole('link', { name: /^Investimentos/ }).click()
  await expect(page).toHaveURL('/mais/projetos/investimentos')
  await expect(page.getByRole('heading', { level: 1, name: 'Investimentos' })).toBeVisible()
  await expect(page.getByText(DISCLAIMER)).toBeVisible()

  await page.getByRole('link', { name: 'Simular juros compostos' }).click()
  await expect(page).toHaveURL('/mais/projetos/investimentos/simulador')
  await expect(
    page.getByRole('heading', { level: 1, name: 'Simulador de juros compostos' }),
  ).toBeVisible()
  await expect(page.getByText(DISCLAIMER)).toBeVisible()

  await page.getByLabel('Valor inicial (R$)').fill('1000')
  await page.getByLabel('Aporte mensal (R$)').fill('100')
  await page.getByLabel('Prazo (anos, de 1 a 50)').fill('5')
  // The first row may come filled with an indicator or empty: either way, the person's own values win.
  await page.getByLabel('Nome do cenário 1').fill('Meu cenário')
  await page.getByLabel('Taxa ao ano (%) do cenário 1').fill('10')
  await page.getByRole('button', { name: 'Simular', exact: true }).click()

  await expect(page.getByRole('heading', { level: 2, name: 'Resultado' })).toBeVisible()
  const result = page.getByRole('region', { name: 'Meu cenário' })
  await expect(result).toContainText('Saldo final')
  await expect(result).toContainText('Total aportado')
  await expect(page.getByText(SIMULATOR_NOTE)).toBeVisible()
})

/** A project in progress, as its page leaves it: the model's project, saved, then "Começar a vender". */
async function startFoodVenture(page: Page): Promise<string> {
  await createFoodVenture(page)
  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name: TEMPLATE_NAME })).toBeVisible()
  await page.getByRole('button', { name: 'Mudar o status' }).click()
  const sheet = page.getByRole('dialog', { name: 'Status do projeto' })
  await sheet.getByRole('button', { name: 'Começar a vender', exact: true }).click()
  await sheet.getByRole('button', { name: 'Confirmar' }).click()
  await expect(sheet).toBeHidden()
  await expect(page.getByText('Em andamento', { exact: true })).toBeVisible()
  const id = /\/mais\/projetos\/([^/]+)$/.exec(page.url())?.[1]
  expect(id, 'the project id in the URL').toBeTruthy()
  return id!
}

/** Opens the form for a kind ("gasto" or "receita") with the project field ready. */
async function openMarkableForm(page: Page, kind: 'gasto' | 'receita'): Promise<void> {
  await expect(async () => {
    await page.goto(kind === 'receita' ? '/lancar?tipo=receita' : '/lancar')
    await expect(page.getByLabel('Projeto (opcional)')).toBeVisible({ timeout: 3_000 })
  }).toPass({ timeout: 45_000 })
}

/** Records a transaction marked with the project: the digits are cents, the category its label. */
async function recordMarked(
  page: Page,
  kind: 'gasto' | 'receita',
  digits: string,
  category: string,
): Promise<void> {
  await openMarkableForm(page, kind)
  await typeAmount(page, digits)
  await page.getByText(category, { exact: true }).click()
  await page.getByLabel('Projeto (opcional)').selectOption({ label: TEMPLATE_NAME })
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(
    notices(page).getByText(kind === 'gasto' ? 'Gasto salvo' : 'Receita salva'),
  ).toBeVisible()
  await expect(page).toHaveURL('/inicio')
}

test('markATransactionAndSeeTheActual: an expense and an income marked with the project show in the real versus planned', async ({
  page,
}) => {
  await signInWithModules(page)
  await startFoodVenture(page)
  const venturePage = page.url()

  await recordMarked(page, 'gasto', '80000', '🛒 Mercado')
  await recordMarked(page, 'receita', '30000', '💼 Salário')
  // Saved on the device first: the real only counts them once they reached the server.
  await waitForQueueToEmpty(page)

  await page.goto(venturePage)
  await page.getByRole('link', { name: 'Real vs. planejado ›' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/real$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Real vs. planejado' })).toBeVisible()

  const real = page.getByRole('region', { name: 'Real', exact: true })
  await expect(real).toContainText(money('500,00'))
  await expect(real).toContainText(/ainda não se pagou: faltam\s+R\$\s500,00/)

  // Both land in the same month: one row, with the income and the expense.
  const month = page.getByRole('row', { name: /^\p{L}+\/\d{4}/u })
  await expect(month).toHaveCount(1)
  await expect(month).toContainText(money('300,00'))
  await expect(month).toContainText(money('800,00'))
})

test('offlineMarkedTransactionSyncs: an income marked with the project while offline syncs and shows in the real', async ({
  page,
  context,
}) => {
  await signInWithModules(page)
  const id = await startFoodVenture(page)
  await waitForOfflineReady(page)
  // The projects are kept on the device: load the form online, then lose the network.
  await openMarkableForm(page, 'receita')

  await context.setOffline(true)
  await typeAmount(page, '30000')
  await page.getByText('💼 Salário', { exact: true }).click()
  await page.getByLabel('Projeto (opcional)').selectOption({ label: TEMPLATE_NAME })
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(notices(page).getByText('Receita salva')).toBeVisible()

  await page
    .getByRole('navigation', { name: 'Navegação principal' })
    .getByRole('link', { name: 'Lançamentos' })
    .click()
  const income = page.getByRole('listitem').filter({ hasText: '💼 Salário' })
  await expect(income).toContainText('Aguardando sinal')

  // Back online, the queue sends it with its project.
  await context.setOffline(false)
  await expect(income).not.toContainText('Aguardando sinal', { timeout: 20_000 })

  await page.goto(`/mais/projetos/${id}/real`)
  await expect(page.getByRole('heading', { level: 1, name: 'Real vs. planejado' })).toBeVisible()
  const month = page.getByRole('row', { name: /^\p{L}+\/\d{4}/u })
  await expect(month).toHaveCount(1)
  await expect(month).toContainText(money('300,00'))
})

test('filterFromTheProject: "Ver lançamentos do projeto" lists only the marked ones', async ({
  page,
}) => {
  await signInWithModules(page)
  const id = await startFoodVenture(page)

  await recordMarked(page, 'gasto', '1200', '🛒 Mercado')
  await recordExpense(page, '700', '🚌 Transporte')
  await waitForQueueToEmpty(page)

  await page.goto(`/mais/projetos/${id}/real`)
  await page.getByRole('link', { name: 'Ver lançamentos do projeto' }).click()
  // The link opens the project's newest month.
  await expect(page).toHaveURL(new RegExp(`/lancamentos\\?projeto=${id}&mes=\\d{4}-\\d{2}$`))
  await expect(page.getByRole('listitem').filter({ hasText: '🛒 Mercado' })).toBeVisible()
  await expect(page.getByRole('listitem').filter({ hasText: '🚌 Transporte' })).toHaveCount(0)
})

test('recipeProductSuggestsAPriceAndSaves: builds a recipe cost sheet, uses the suggested price, saves and reloads', async ({
  page,
}) => {
  await signInWithModules(page)
  await page.goto('/mais/projetos/comecar')
  await page.getByRole('button', { name: /^Em branco/ }).click()

  const sheet = page.getByRole('dialog', { name: 'Projeto em branco' })
  await sheet.getByLabel('Nome do projeto').fill('Chocotones')
  await sheet.getByLabel('Tipo').selectOption('FOOD')
  await sheet.getByRole('button', { name: 'Criar projeto' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)

  await page.getByLabel('Valor da sua hora (R$)').fill('15,00')
  await page.getByLabel('Taxa do cartão (%)').fill('3')
  await page.getByLabel('Margem desejada (%)').fill('50')

  const supplies = [
    { name: 'Manteiga', kind: 'INGREDIENT', qty: '500', unit: 'g', price: '29,90' },
    { name: 'Farinha', kind: 'INGREDIENT', qty: '1000', unit: 'g', price: '6,00' },
    { name: 'Chocolate', kind: 'INGREDIENT', qty: '1000', unit: 'g', price: '44,10' },
    { name: 'Forma', kind: 'PACKAGING', qty: '25', unit: 'un', price: '24,00' },
  ]
  for (let i = 0; i < supplies.length; i += 1) {
    const supply = supplies[i]!
    await page.getByRole('button', { name: 'Acrescentar insumo' }).click()
    const group = page.getByRole('group', { name: `Insumo ${i + 1}` })
    await group.getByLabel('Nome', { exact: true }).fill(supply.name)
    await group.getByLabel('Tipo do insumo').selectOption(supply.kind)
    await group.getByLabel('Unidade', { exact: true }).selectOption(supply.unit)
    await group.getByLabel('Pacote', { exact: true }).fill(supply.qty)
    await group.getByLabel('Preço do pacote (R$)').fill(supply.price)
  }

  await page.getByRole('button', { name: 'Acrescentar produto' }).click()
  const product = page.getByRole('group', { name: 'Produto 1' })
  await product.getByLabel('Nome', { exact: true }).fill('Chocotone')
  await product.getByLabel('Preço de venda (R$)').fill('29,90')
  await product.getByLabel('Como calcular o custo').selectOption('RECIPE')

  const lines = [
    { supply: 'Manteiga', qty: '250', per: 'BATCH' },
    { supply: 'Farinha', qty: '500', per: 'BATCH' },
    { supply: 'Chocolate', qty: '500', per: 'BATCH' },
    { supply: 'Forma', qty: '1', per: 'UNIT' },
  ]
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i]!
    await product.getByRole('button', { name: 'Acrescentar insumo na ficha' }).click()
    await product.getByLabel('Insumo', { exact: true }).nth(i).selectOption({ label: line.supply })
    await product.getByLabel('Quantidade').nth(i).fill(line.qty)
    await product.getByLabel('Aplicação').nth(i).selectOption(line.per)
  }

  await product.getByLabel('Rendimento').fill('4')
  await product.getByLabel('Perda (%)').fill('5')
  await product.getByLabel('Minutos de trabalho').fill('45')
  await product.getByLabel('Vendas previstas por mês').fill('10')

  await expect(product).toContainText(money('11,46'))
  await expect(product).toContainText(money('2,81'))
  await expect(product).toContainText(money('30,50'))

  await product.getByRole('button', { name: 'Usar este preço' }).click()
  await expect(product.getByLabel('Preço de venda (R$)')).toHaveValue('30,50')

  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+$/)
  await page.reload()
  await expect(page.getByRole('heading', { level: 1, name: 'Chocotones' })).toBeVisible()
  await expect(page.getByRole('region', { name: 'Prévia das contas' })).toContainText(money('2,81'))

  await page.getByRole('link', { name: 'Editar' }).click()
  await expect(page).toHaveURL(/\/editar$/)
  await expect(page.getByLabel('Valor da sua hora (R$)')).toHaveValue('15,00')
  await expect(page.getByLabel('Taxa do cartão (%)')).toHaveValue('3')
  await expect(page.getByLabel('Margem desejada (%)')).toHaveValue('50')
  const reloadedProduct = page.getByRole('group', { name: 'Produto 1' })
  await expect(reloadedProduct.getByLabel('Preço de venda (R$)')).toHaveValue('30,50')
  await expect(reloadedProduct.getByLabel('Como calcular o custo')).toHaveValue('RECIPE')
  await expect(reloadedProduct.getByLabel('Rendimento')).toHaveValue('4')
  await expect(reloadedProduct.getByLabel('Perda (%)')).toHaveValue('5')
  await expect(reloadedProduct.getByLabel('Minutos de trabalho')).toHaveValue('45')
  await expect(reloadedProduct.getByLabel('Insumo', { exact: true })).toHaveCount(4)
})

test('createChristmasSeasonTemplateAndCheckScenarios: creates Doces de Natal season project, checks figures and scenarios, saves and reloads', async ({
  page,
}) => {
  await signInWithModules(page)
  await page.goto('/mais/projetos/comecar')
  await page.getByRole('button', { name: /^Culinária/ }).click()
  await page.getByRole('button', { name: 'Doces de Natal', exact: true }).click()

  const sheet = page.getByRole('dialog', { name: 'Começar com o modelo' })
  await expect(sheet.getByLabel('Nome do projeto')).toHaveValue('Doces de Natal')
  await sheet.getByRole('button', { name: 'Criar projeto' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Editar projeto' })).toBeVisible()

  await expect(page.getByLabel('Período', { exact: true })).toHaveValue('SEASON')
  const startsOn = await page.getByLabel('Início da temporada', { exact: true }).inputValue()
  const endsOn = await page.getByLabel('Fim da temporada', { exact: true }).inputValue()
  expect(startsOn).toMatch(/^\d{4}-11-01$/)
  expect(endsOn).toMatch(/^\d{4}-12-24$/)
  await expect(
    page.getByRole('heading', { name: 'Custos fixos da temporada', exact: true }),
  ).toBeVisible()

  const preview = page.getByRole('region', { name: 'Prévia das contas' })
  await expect(preview).toContainText('19 unidades')
  await expect(preview).toContainText('Se paga na unidade 19')
  await expect(preview).toContainText('Sobra da temporada')
  await expect(preview).toContainText(money('1.663,00'))

  const scenarios = page.getByRole('region', { name: 'Cenários da temporada' })
  await expect(scenarios.getByRole('rowheader', { name: '50%', exact: true })).toBeVisible()
  await expect(scenarios.getByRole('rowheader', { name: '100%', exact: true })).toBeVisible()
  await expect(scenarios.getByRole('rowheader', { name: '150%', exact: true })).toBeVisible()
  await expect(scenarios).toContainText(money('641,50'))
  await expect(scenarios).toContainText(money('1.663,00'))
  await expect(scenarios).toContainText(money('2.684,50'))

  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+$/)
  await page.reload()

  await expect(page.getByRole('heading', { level: 1, name: 'Doces de Natal' })).toBeVisible()
  await expect(page.getByText(`Temporada (${startsOn} a ${endsOn})`)).toBeVisible()
  const savedPreview = page.getByRole('region', { name: 'Prévia das contas' })
  await expect(savedPreview).toContainText('19 unidades')
  await expect(savedPreview).toContainText('Se paga na unidade 19')
  await expect(savedPreview).toContainText('Sobra da temporada')
  await expect(savedPreview).toContainText(money('1.663,00'))
})

test('offlineSaleSyncsOnce: registers a sale offline, syncs once without duplicating, shows detail and product sales', async ({
  page,
  context,
}) => {
  await signInWithModules(page)
  await page.goto('/mais/projetos/comecar')
  await page.getByRole('button', { name: /^Culinária/ }).click()
  await page.getByRole('button', { name: 'Doces de Natal', exact: true }).click()

  const sheet = page.getByRole('dialog', { name: 'Começar com o modelo' })
  await sheet.getByRole('button', { name: 'Criar projeto' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)
  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+$/)

  await page.getByRole('button', { name: 'Mudar o status' }).click()
  const statusSheet = page.getByRole('dialog', { name: 'Status do projeto' })
  await statusSheet.getByRole('button', { name: 'Começar a vender', exact: true }).click()
  await statusSheet.getByRole('button', { name: 'Confirmar' }).click()
  await expect(statusSheet).toBeHidden()
  await expect(page.getByText('Em andamento', { exact: true })).toBeVisible()

  const ventureUrl = page.url()
  await waitForOfflineReady(page)

  // Open Register Sale online once so useVenture is cached on device.
  await page.getByRole('link', { name: 'Registrar venda' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/vender$/)
  await expect(page.getByLabel('Produto')).toBeVisible()

  await context.setOffline(true)
  await page.getByLabel('Quantidade').fill('3')
  await page.getByLabel('Preço da unidade (R$)').fill('33,00')
  await expect(page.getByText(money('99,00'))).toBeVisible()
  await page.getByRole('button', { name: 'Salvar venda' }).click()
  await expect(notices(page).getByText('Venda registrada.')).toBeVisible()
  await expect(page).toHaveURL(ventureUrl)

  await page.goto('/lancamentos')
  await expect(page.getByText('Aguardando sinal')).toBeVisible()

  await context.setOffline(false)
  await waitForQueueToEmpty(page)

  await page.goto('/lancamentos')
  await page.getByText(money('99,00')).first().click()
  await expect(page.getByText('Venda: 3 × Chocotone 250 g')).toBeVisible()

  await page.goto(ventureUrl)
  await page.getByRole('link', { name: 'Real vs. planejado ›' }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/real$/)
  const productTable = page.getByRole('table', { name: 'Vendas por produto' })
  await expect(productTable).toContainText('Chocotone 250 g')
  await expect(productTable).toContainText('3')
  await expect(productTable).toContainText(money('99,00'))
})
