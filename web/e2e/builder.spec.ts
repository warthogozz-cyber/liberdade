import {
  buyFamilyPlan,
  completeGoogleSignIn,
  createFamily,
  createInvitation,
  currentWorkspaceId,
  expect,
  invitationBudget,
  joinAsYouth,
  newUser,
  openInvitation,
  recordExpense,
  signInBudget,
  signInWithGoogle,
  test,
  withContext,
} from './support.ts'
import { API_URL } from './urls.ts'

async function enableModules(page: Parameters<typeof currentWorkspaceId>[0], keys: string[]) {
  const ws = await currentWorkspaceId(page)
  const csrf = (await (await page.request.get(`${API_URL}/v1/csrf`)).json()) as {
    headerName: string
    token: string
  }
  const headers = { [csrf.headerName]: csrf.token }
  for (const key of keys) {
    const res = await page.request.put(`${API_URL}/v1/workspaces/${ws}/modules/${key}`, {
      headers,
      data: { enabled: true },
    })
    expect(res.ok(), `enable module ${key}`).toBe(true)
  }
}

test.describe('builder tour, template creation and persistence', () => {
  test.use({ tips: true })

  test('enablesBuilderCompletesTourCreatesTemplateEditsAndSaves', async ({ page }) => {
    test.setTimeout(180_000)
    await signInWithGoogle(page, newUser())
    await createFamily(page)

    await page.goto('/mais/modulos')
    const builderSwitch = page.getByRole('switch', { name: 'Construtor' })
    await builderSwitch.click()
    await expect(builderSwitch).toHaveAttribute('aria-checked', 'true')

    await page.goto('/mais/construtor')
    await expect(page.getByRole('heading', { level: 1, name: 'Construtor' })).toBeVisible()

    // Complete the 3-step tour.
    const dialog = page.getByRole('dialog')
    await expect(dialog).toContainText(
      'Crie quadros com nomes claros para somar, ratear ou comparar contas da família.',
    )
    await dialog.getByRole('button', { name: 'Próximo' }).click()
    await expect(dialog).toContainText(
      'Comece de um modelo pronto e ajuste os valores para a realidade da sua casa.',
    )
    await dialog.getByRole('button', { name: 'Próximo' }).click()
    await expect(dialog).toContainText(
      'Use variáveis nomeadas e fórmulas simples; os totais se atualizam na hora.',
    )
    await dialog.getByRole('button', { name: 'Concluir' }).click()
    await expect(dialog).toHaveCount(0)

    // Open template gallery and create board from "Rateio de despesas da casa".
    await page.getByRole('link', { name: 'Ver modelos prontos' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'Modelos prontos' })).toBeVisible()

    const templateCard = page
      .locator('main ul > li')
      .filter({ hasText: 'Rateio de despesas da casa' })
    await templateCard.getByRole('button', { name: 'Usar modelo' }).click()

    await expect(
      page.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
    ).toBeVisible()
    await expect(page.getByText(/R\$\s*1\.300,00/).first()).toBeVisible()

    // Edit pessoas 2 -> 4: recalculates synchronously to R$ 650,00.
    await page.getByRole('textbox', { name: /Pessoas na casa/ }).fill('4')
    await expect(page.getByText(/R\$\s*650,00/).first()).toBeVisible()

    // Add a row, save, reload and confirm persistence.
    await page.getByRole('button', { name: 'Adicionar linha' }).click()
    await page.getByRole('button', { name: 'Salvar' }).click()
    await expect(page.getByText('Alterações salvas.')).toBeVisible()

    await page.reload()
    await expect(
      page.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
    ).toBeVisible()
    await expect(page.getByText(/R\$\s*650,00/).first()).toBeVisible({ timeout: 15_000 })
  })
})

test('viewerRunsWhatIfSimulationInMemoryWithoutPersisting', async ({ page, browser }) => {
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await enableModules(page, ['builder'])

  await page.goto('/mais/construtor/modelos')
  const templateCard = page
    .locator('main ul > li')
    .filter({ hasText: 'Rateio de despesas da casa' })
  await templateCard.getByRole('button', { name: 'Usar modelo' }).click()
  await expect(
    page.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
  ).toBeVisible()
  const boardUrl = new URL(page.url()).pathname

  const inviteUrl = await createInvitation(page, 'Vini', 'Leitor')

  await withContext(browser, async (_context, viewerPage) => {
    await openInvitation(viewerPage, inviteUrl, /convidou você para a .+ como Leitor/)
    await invitationBudget.reserve(1)
    await signInBudget.reserve(1)
    await viewerPage.getByRole('button', { name: 'Entrar com Google' }).click()
    await completeGoogleSignIn(viewerPage, newUser('Vini'))
    await expect(viewerPage.getByRole('button', { name: 'Entrar na família' })).toBeVisible()
    await invitationBudget.reserve(1)
    await viewerPage.getByRole('button', { name: 'Entrar na família' }).click()
    await expect(viewerPage).toHaveURL(/\/(inicio|lancar)/)

    await viewerPage.goto(boardUrl)
    await expect(
      viewerPage.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
    ).toBeVisible()
    await expect(
      viewerPage.getByText(
        'Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família.',
      ),
    ).toBeVisible()
    await expect(viewerPage.getByRole('button', { name: 'Salvar' })).toHaveCount(0)

    // Edit in memory -> recalculates to R$ 650,00.
    await viewerPage.getByRole('textbox', { name: /Pessoas na casa/ }).fill('4')
    await expect(viewerPage.getByText(/R\$\s*650,00/).first()).toBeVisible()

    // Reset back to family values -> R$ 1.300,00.
    await viewerPage.getByRole('button', { name: 'Voltar aos valores da família' }).click()
    await expect(viewerPage.getByText(/R\$\s*1\.300,00/).first()).toBeVisible()

    // Reload confirms saved board is untouched.
    await viewerPage.reload()
    await expect(viewerPage.getByText(/R\$\s*1\.300,00/).first()).toBeVisible()
  })
})

test('youthCannotSeeOrOpenBuilder', async ({ page, browser }) => {
  test.skip(browser.browserType().name() !== 'chromium', 'WebKit has no virtual passkey device')
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await enableModules(page, ['builder', 'markets'])

  const youthLink = await createInvitation(page, 'Leo', 'Jovem')

  await withContext(browser, async (_context, youthPage) => {
    await joinAsYouth(youthPage, youthLink, 'Leo')

    await youthPage.goto('/mais')
    await expect(youthPage.getByRole('link', { name: 'Feira' })).toBeVisible()
    await expect(youthPage.getByRole('link', { name: 'Construtor' })).toHaveCount(0)

    await youthPage.goto('/mais/como-funciona')
    await expect(youthPage.getByRole('heading', { level: 2, name: 'Feira' })).toBeVisible()
    await expect(youthPage.getByRole('heading', { level: 2, name: 'Construtor' })).toHaveCount(0)

    await youthPage.goto('/mais/construtor')
    await expect(youthPage).toHaveURL(/\/mais$/)
  })
})

test('connectsOfficialIndicatorAndLedgerAggregateAndRendersAccessibleChart', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await buyFamilyPlan(page, request)
  await enableModules(page, ['builder', 'indicators'])
  await recordExpense(page, '25000', '🛒 Mercado')

  await page.goto('/mais/construtor/modelos')
  const templateCard = page
    .locator('main ul > li')
    .filter({ hasText: 'Rateio de despesas da casa' })
  await templateCard.getByRole('button', { name: 'Usar modelo' }).click()
  await expect(
    page.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
  ).toBeVisible()

  // Connect first added variable to Selic (official BCB indicator).
  await page.getByRole('button', { name: 'Adicionar variável' }).click()
  const connectButtons = page.getByRole('button', { name: 'Conectar dado' })
  await connectButtons.last().click()
  const selicSelect = page.getByLabel('Fonte conectada')
  await expect(selicSelect).toBeEnabled()
  await selicSelect.selectOption('INDICATOR_SELIC_TARGET')

  // Connect second added variable to monthly ledger expenses.
  await page.getByRole('button', { name: 'Adicionar variável' }).click()
  await page.getByRole('button', { name: 'Conectar dado' }).last().click()
  const ledgerSelect = page.getByLabel('Fonte conectada')
  await expect(ledgerSelect).toBeEnabled()
  await ledgerSelect.selectOption('LEDGER_MONTH_EXPENSE')

  // Save and refresh bindings.
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(page.getByText('Alterações salvas.')).toBeVisible()
  await page.getByRole('button', { name: 'Atualizar valores conectados' }).click()
  await expect(page.getByText('Alterações salvas.')).toBeVisible()

  // CVM disclaimer + SourceStamp visible.
  await expect(
    page.getByText('Conteúdo educativo. Não é recomendação de investimento.'),
  ).toBeVisible()
  await expect(page.getByText('Banco Central do Brasil')).toBeVisible()

  // Accessible chart + equivalent HTML table.
  const chart = page.locator('[data-chart]')
  await expect(chart).toHaveAttribute('aria-hidden', 'true')
  const chartTable = page.getByRole('table', { name: 'Despesas por item' })
  await expect(chartTable).toBeVisible()
  await expect(chartTable.locator('caption')).toBeVisible()
  expect(await chartTable.locator('th[scope="col"]').count()).toBeGreaterThanOrEqual(2)

  // No horizontal overflow on desktop or 375px mobile viewports.
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - window.innerWidth,
  )
  expect(overflow).toBeLessThanOrEqual(1)
})
