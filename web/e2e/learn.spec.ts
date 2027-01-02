import {
  buyFamilyPlan,
  createFamily,
  createInvitation,
  currentWorkspaceId,
  expect,
  joinAsYouth,
  newUser,
  notices,
  setModules,
  signInWithGoogle,
  test,
  typeAmount,
  withContext,
} from './support.ts'
import { API_URL } from './urls.ts'

test.describe('learn tour and achievement', () => {
  test.use({ tips: true })

  test('enablesLearnCompletesTourLessonAndAchievement', async ({ page }) => {
    test.setTimeout(180_000)
    await signInWithGoogle(page, newUser())
    await createFamily(page)

    await page.goto('/mais/modulos')
    await page.getByRole('switch', { name: 'Aprender' }).click()
    await expect(page.getByRole('switch', { name: 'Aprender' })).toHaveAttribute(
      'aria-checked',
      'true',
    )
    await page.getByRole('switch', { name: 'Conquistas' }).click()
    await expect(page.getByRole('switch', { name: 'Conquistas' })).toHaveAttribute(
      'aria-checked',
      'true',
    )

    await page.goto('/mais/aprender')
    await expect(page.getByRole('heading', { level: 1, name: 'Aprender' })).toBeVisible()

    // Complete the 3-step tour.
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText(
      'Escolha uma trilha curta para aprender no seu ritmo, passo a passo.',
    )
    await dialog.getByRole('button', { name: 'Próximo' }).click()
    await expect(dialog).toContainText(
      'Use os simuladores para testar cenários com juros, parcelas ou reserva.',
    )
    await dialog.getByRole('button', { name: 'Próximo' }).click()
    await expect(dialog).toContainText(
      'Consulte o glossário e as fontes oficiais sempre que quiser revisar um termo.',
    )
    await dialog.getByRole('button', { name: 'Concluir' }).click()
    await expect(dialog).toHaveCount(0)

    // Open a track and mark a lesson as done.
    await page.getByRole('link', { name: /Organizar o mês sem aperto/ }).click()
    await expect(
      page.getByRole('heading', { level: 1, name: 'Organizar o mês sem aperto' }),
    ).toBeVisible()

    const lesson = page.getByRole('article', { name: 'Olhar entradas e saídas' })
    await lesson.getByRole('button', { name: 'Marcar como feita' }).click()
    await expect(lesson.getByRole('button', { name: 'Feita' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    // Confirm the achievement unlocked in /mais/conquistas.
    await page.goto('/mais/conquistas')
    await expect(page.getByRole('heading', { level: 1, name: 'Conquistas' })).toBeVisible()
    await expect(page.getByText('Primeira lição')).toBeVisible()
  })
})

test('filtersGlossaryWithoutAccentsAndOpensReferences', async ({ page }) => {
  test.setTimeout(120_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  await page.goto('/mais/aprender/glossario')
  await expect(page.getByRole('heading', { level: 1, name: 'Glossário' })).toBeVisible()

  const search = page.getByLabel('Buscar termo ou explicação')
  await search.fill('credito')
  await expect(
    page
      .getByRole('term')
      .filter({ hasText: /Rotativo|CET|FGC/ })
      .first(),
  ).toBeVisible()

  await search.fill('liquidez')
  await expect(page.getByRole('term').filter({ hasText: /^Liquidez$/ })).toBeVisible()

  await page.goto('/mais/aprender/referencias')
  await expect(page.getByRole('heading', { level: 1, name: 'Referências oficiais' })).toBeVisible()
  const officialLinks = page.locator('main ul > li > a[href^="https://"]')
  await expect(officialLinks).toHaveCount(7)
})

test('runsAllFourSimulators', async ({ page }) => {
  test.setTimeout(180_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  const scenarios: { path: string; heading: string; setup?: () => Promise<void> }[] = [
    {
      path: '/mais/aprender/simuladores/compound',
      heading: 'Juros compostos e tempo',
      setup: async () => {
        await page.getByLabel('Taxa anual (% a.a.)').fill('10,00')
      },
    },
    {
      path: '/mais/aprender/simuladores/cash-vs-installments',
      heading: 'À vista ou parcelado',
      setup: async () => {
        await page.getByLabel('Rendimento anual de referência (% a.a.)').fill('10,00')
      },
    },
    {
      path: '/mais/aprender/simuladores/debt-vs-save',
      heading: 'Quitar dívida ou guardar',
      setup: async () => {
        await page.getByLabel('Valor extra mensal opcional (R$)').fill('200,00')
        await page.getByLabel('Rendimento anual de referência (% a.a.)').fill('10,00')
      },
    },
    {
      path: '/mais/aprender/simuladores/reserve-planner',
      heading: 'Planejador de reserva',
      setup: async () => {
        await page.getByLabel('Custo mensal essencial (R$)').fill('3000,00')
        await page.getByLabel('Reserva atual (R$)').fill('9000,00')
      },
    },
  ]

  for (const scenario of scenarios) {
    await page.goto(scenario.path)
    await expect(page.getByRole('heading', { level: 1, name: scenario.heading })).toBeVisible()
    await scenario.setup?.()
    await page.getByRole('button', { name: 'Simular' }).click()

    await expect(
      page.getByRole('heading', { level: 2, name: 'Resultado da simulação' }),
    ).toBeVisible()
    const chart = page.locator('[data-chart]')
    await expect(chart).toHaveAttribute('aria-hidden', 'true')

    const table = page.getByRole('table')
    await expect(table).toBeVisible()
    await expect(table.locator('caption')).toBeVisible()
    const headers = table.locator('th[scope="col"]')
    expect(await headers.count()).toBeGreaterThanOrEqual(2)
  }
})

test('youthSeesAllowanceTrackFirstAndNoReservePrefill', async ({ page, browser }) => {
  test.skip(browser.browserType().name() !== 'chromium', 'WebKit has no virtual passkey device')
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  // Seed a positive reserve account and manual essential cost as OWNER.
  await page.goto('/mais/contas')
  await page.getByRole('button', { name: 'Nova conta' }).click()
  const createDialog = page.getByRole('dialog', { name: 'Nova conta' })
  await createDialog.getByLabel('Nome', { exact: true }).fill('Reserva Família')
  await createDialog.getByRole('radio', { name: 'Poupança', exact: true }).check()
  await typeAmount(createDialog, '1000000')
  await createDialog.getByRole('button', { name: 'Salvar' }).click()
  await expect(page.getByRole('button', { name: /Reserva Família/ })).toBeVisible()

  await page.getByRole('button', { name: /Reserva Família/ }).click()
  const editDialog = page.getByRole('dialog', { name: 'Reserva Família' })
  await editDialog.getByRole('checkbox', { name: 'Esta conta é reserva' }).check()
  await editDialog.getByRole('button', { name: 'Salvar' }).click()
  await expect(editDialog).toBeHidden()

  await page.goto('/planejar/reserva')
  await expect(page.getByRole('heading', { level: 1, name: 'Reserva' })).toBeVisible()
  await page.getByLabel('Gasto mensal da família').fill('3000,00')
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(notices(page).getByText('Reserva atualizada.')).toBeVisible()

  const youthLink = await createInvitation(page, 'Bia', 'Jovem')

  await withContext(browser, async (_context, youthPage) => {
    await joinAsYouth(youthPage, youthLink, 'Bia')

    await youthPage.goto('/mais/aprender')
    await expect(youthPage.getByRole('heading', { level: 1, name: 'Aprender' })).toBeVisible()
    const firstTrack = youthPage.locator('section a[href^="/mais/aprender/trilhas/"]').first()
    await expect(firstTrack).toContainText('Mesada e meu primeiro dinheiro')

    await youthPage.goto('/mais/aprender/simuladores/reserve-planner')
    await expect(
      youthPage.getByRole('heading', { level: 1, name: 'Planejador de reserva' }),
    ).toBeVisible()
    await expect(youthPage.getByLabel('Custo mensal essencial (R$)')).toHaveValue('')
    await expect(youthPage.getByLabel('Reserva atual (R$)')).toHaveValue('')
    await expect(youthPage.getByText('Valor vindo do seu Planejamento')).toHaveCount(0)
  })
})

function daysAgoIso(days: number): string {
  const date = new Date(Date.now() - days * 86_400_000)
  return date.toISOString().slice(0, 10)
}

test('personalInflationFlowsFromFeiraToCompoundSimulator', async ({ page, request }) => {
  test.setTimeout(180_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await buyFamilyPlan(page, request)

  const ws = await currentWorkspaceId(page)
  const csrf = (await (await page.request.get(`${API_URL}/v1/csrf`)).json()) as {
    headerName: string
    token: string
  }
  const headers = { [csrf.headerName]: csrf.token }

  for (const key of ['learn', 'markets']) {
    const toggle = await page.request.put(`${API_URL}/v1/workspaces/${ws}/modules/${key}`, {
      headers,
      data: { enabled: true },
    })
    expect(toggle.ok(), `enable module ${key}`).toBe(true)
  }

  const marketRes = await page.request.post(`${API_URL}/v1/workspaces/${ws}/markets`, {
    headers,
    data: { name: 'Feira Aprender E2E', kind: 'SUPERMARKET', lat: null, lon: null },
  })
  expect(marketRes.status()).toBe(201)
  const market = (await marketRes.json()) as { ref: string }

  const older = daysAgoIso(60)
  const recent = daysAgoIso(2)
  const basket: { name: string; unit: string; start: string; end: string }[] = [
    { name: 'Arroz E2E', unit: 'KG', start: '10.00', end: '11.00' },
    { name: 'Feijao E2E', unit: 'KG', start: '10.00', end: '12.00' },
    { name: 'Leite E2E', unit: 'L', start: '10.00', end: '10.00' },
  ]
  for (const item of basket) {
    const first = await page.request.post(`${API_URL}/v1/workspaces/${ws}/markets/prices`, {
      headers,
      data: {
        marketRef: market.ref,
        productId: null,
        newProductName: item.name,
        unit: item.unit,
        quantity: null,
        unitPrice: item.start,
        observedOn: older,
      },
    })
    expect(first.status(), `first price for ${item.name}`).toBe(201)
    const created = (await first.json()) as { productId: string }

    const second = await page.request.post(`${API_URL}/v1/workspaces/${ws}/markets/prices`, {
      headers,
      data: {
        marketRef: market.ref,
        productId: created.productId,
        newProductName: null,
        unit: item.unit,
        quantity: null,
        unitPrice: item.end,
        observedOn: recent,
      },
    })
    expect(second.status(), `second price for ${item.name}`).toBe(201)
  }

  // Right after plan and module updates, a first load can bounce on cached module state.
  const inflationInput = page.getByLabel('Inflação anual opcional (% a.a.)')
  await expect(async () => {
    await page.goto('/mais/aprender/simuladores/compound')
    await expect(inflationInput).toHaveValue('10,00', { timeout: 5_000 })
  }).toPass({ timeout: 45_000 })

  await expect(page.getByText('Inflação da feira nos últimos 12 meses')).toBeVisible()
  await page.getByLabel('Taxa anual (% a.a.)').fill('10,00')
  await page.getByRole('button', { name: 'Simular' }).click()

  await expect(
    page.getByRole('heading', { level: 2, name: 'Resultado da simulação' }),
  ).toBeVisible()
  await expect(page.getByText('Poder de compra real')).toBeVisible()
  await expect(page.getByText('0,00%', { exact: true })).toBeVisible()
})
