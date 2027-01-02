import { fileURLToPath } from 'node:url'
import AxeBuilder from '@axe-core/playwright'
import type { Locator, Page } from '@playwright/test'
import {
  acceptDocuments,
  addTagAndMethod,
  addVirtualAuthenticator,
  buyFamilyPlan,
  completeGoogleSignIn,
  createFamily,
  createInvitation,
  createRule,
  expect,
  joinAsYouth,
  money,
  newUser,
  openInvitation,
  familyMonth,
  recordExpense,
  seedBudgetLimit,
  seedGoal,
  setModules,
  signInBudget,
  signInWithGoogle,
  stubFirstReauthRequired,
  test,
  typeAmount,
  waitForQueueToEmpty,
  withContext,
} from './support.ts'
import {
  addToList,
  chooseMarket,
  expectMarketChoice,
  fillItem,
  freshReceipt,
  ITEM_NAME,
  openFeira,
  openKeyField,
  RECEIPT_MARKET,
  registerReceipt,
  RICE_NAME,
  SECOND_MARKET,
  submitKey,
} from './receipts.ts'

const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']

/**
 * Checks the page against WCAG 2.2 AA in the light and dark themes, once its `<h1>` and the content
 * that `ready` points at are on the screen.
 */
async function expectNoViolations(page: Page, heading: string, ready: Locator): Promise<void> {
  await expectNoViolationsWith(page, ready, () =>
    expect(page.getByRole('heading', { level: 1, name: heading })).toBeVisible(),
  )
}

/** The same check with a sheet or dialog open, which hides the page's own heading from the tree. */
async function expectNoViolationsOpen(page: Page, ready: Locator): Promise<void> {
  await expectNoViolationsWith(page, ready, async () => {})
}

async function expectNoViolationsWith(
  page: Page,
  ready: Locator,
  ensureHeading: () => Promise<void>,
): Promise<void> {
  for (const colorScheme of ['light', 'dark'] as const) {
    // Without motion, a sheet is fully opaque at once: axe would read colors mid-fade-in.
    await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' })
    await ensureHeading()
    await expect(ready).toBeVisible()
    const results = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze()
    expect(results.violations, `${page.url()} (${colorScheme})`).toEqual([])
  }
}

test('/entrar meets WCAG 2.2 AA in both themes', async ({ page }) => {
  await page.goto('/entrar')

  await expectNoViolations(
    page,
    'Liberdade',
    page.getByRole('button', { name: 'Entrar com Google' }),
  )
})

test('the public legal pages meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await page.goto('/privacidade')
  await expectNoViolations(
    page,
    'Política de privacidade',
    page.getByRole('heading', { level: 2, name: 'Quem cuida dos seus dados?' }),
  )

  await page.goto('/termos')
  await expectNoViolations(
    page,
    'Termos de uso',
    page.getByRole('heading', { level: 2, name: 'O que é o Liberdade?' }),
  )
})

test('the acceptance gate and the passkey list meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  test.setTimeout(180_000)
  await addVirtualAuthenticator(page)

  // A new person stops at "Antes de começar", so the sign-in stops short of `signInWithGoogle`.
  await signInBudget.reserve(1)
  await page.goto('/entrar')
  await page.getByRole('button', { name: 'Entrar com Google' }).click()
  await completeGoogleSignIn(page, newUser())
  await expectNoViolations(
    page,
    'Antes de começar',
    page.getByRole('checkbox', { name: /Li e aceito os termos/ }),
  )
  await acceptDocuments(page)
  await page.waitForURL('**/boas-vindas')
  await createFamily(page)

  await page.goto('/mais')
  await page.getByRole('button', { name: 'Criar passkey neste aparelho' }).click()
  await expect(page.getByRole('status')).toHaveText('Passkey criada.')

  await page.goto('/mais/privacidade')
  const row = page.getByRole('main').getByRole('listitem').filter({ hasText: 'Criada em' })
  await expectNoViolations(page, 'Privacidade', row)
  await row.getByRole('button', { name: /^Remover passkey/ }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: /^Remover a passkey/ }))
})

test('/boas-vindas meets WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())

  await expectNoViolations(page, 'Olá, Ana! 👋', page.getByRole('button', { name: 'Começar' }))
})

test('the family screens meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  const screens: { path: string; heading: string; ready: Locator }[] = [
    {
      path: '/lancar',
      heading: 'Novo gasto',
      ready: page.getByRole('radio', { name: '🛒 Mercado' }),
    },
    { path: '/inicio', heading: 'Início', ready: page.getByText('Saldo total') },
    {
      path: '/lancamentos',
      heading: 'Lançamentos',
      ready: page.getByText('Nenhum lançamento neste mês.'),
    },
    { path: '/mais', heading: 'Mais', ready: page.getByRole('button', { name: 'Sair' }) },
    {
      path: '/mais/ajustes',
      heading: 'Ajustes',
      ready: page.getByRole('switch', { name: 'Sons de conquista' }),
    },
    {
      path: '/mais/como-funciona',
      heading: 'Como funciona',
      ready: page.getByRole('heading', { level: 2, name: 'Palavras' }),
    },
  ]

  for (const { path, heading, ready } of screens) {
    await page.goto(path)
    await expectNoViolations(page, heading, ready)
  }
})

test('the screens to view and organize meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await recordExpense(page, '1234', '🛒 Mercado')
  await waitForQueueToEmpty(page)

  await expectNoViolations(
    page,
    'Lançamentos',
    page.getByRole('main').getByRole('listitem').filter({ hasText: 'Mercado' }),
  )
  await page.getByRole('main').getByRole('listitem').filter({ hasText: 'Mercado' }).click()
  await expectNoViolationsOpen(page, page.getByRole('link', { name: 'Editar' }))
  await page.keyboard.press('Escape')

  await page.goto('/mais/contas')
  await page.getByRole('button', { name: 'Nova conta' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Nova conta' }))
  await page.keyboard.press('Escape')

  await page.goto('/mais/categorias')
  await page.getByRole('button', { name: 'Nova categoria' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Nova categoria' }))
  await page.keyboard.press('Escape')

  await page.goto('/painel')
  await page.getByRole('group').filter({ hasText: 'Ver tabela' }).first().click()
  await expectNoViolations(
    page,
    'Painel do mês',
    page.getByRole('table', { name: 'Gastos por categoria' }),
  )

  // A transfer needs two accounts: the family starts with one.
  await page.goto('/mais/contas')
  await page.getByRole('button', { name: 'Nova conta' }).click()
  await page
    .getByRole('dialog', { name: 'Nova conta' })
    .getByLabel('Nome', { exact: true })
    .fill('Corrente')
  await page
    .getByRole('dialog', { name: 'Nova conta' })
    .getByRole('button', { name: 'Salvar' })
    .click()
  await expect(page.getByRole('button', { name: /Corrente/ })).toBeVisible()

  await page.goto('/lancar?tipo=transferencia')
  await expectNoViolations(page, 'Nova transferência', page.getByRole('group', { name: 'Para' }))
})

test('the family, privacy and module screens meet WCAG 2.2 AA in both themes', async ({
  browser,
  page,
}) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)

  // A member to open, and an invitation that has not been used, for the anonymous page.
  await withContext(browser, async (_context, youth) => {
    const link = await createInvitation(page, 'Leo', 'Jovem')
    await joinAsYouth(youth, link, 'Leo')

    await page.goto('/mais/familia')
    await expectNoViolations(
      page,
      'Família',
      page.getByRole('main').getByRole('listitem').filter({ hasText: 'Leo' }),
    )
    await page
      .getByRole('main')
      .getByRole('listitem')
      .filter({ hasText: 'Leo' })
      .getByRole('button')
      .click()
    await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Leo' }))
    await page.keyboard.press('Escape')

    // The invite screen with the link made, and the page that link opens, signed out.
    const open = await createInvitation(page, 'Gil', 'Adulto')
    await expectNoViolations(page, 'Convidar alguém', page.getByLabel('Link do convite'))
    await withContext(browser, async (_anonymous, guest) => {
      await openInvitation(guest, open, /convidou você para a .+ como Adulto/)
      await expectNoViolations(
        guest,
        'convidou você',
        guest.getByRole('button', { name: 'Entrar com Google' }),
      )
    })

    await page.goto('/mais/modulos')
    await expectNoViolations(page, 'Módulos', page.getByRole('switch', { name: 'Planejamento' }))

    await page.goto('/mais/privacidade/atividade')
    await expectNoViolations(
      page,
      'Histórico de acessos',
      page.getByRole('main').getByRole('listitem').first(),
    )

    await page.goto('/mais/privacidade')
    await expectNoViolations(
      page,
      'Privacidade',
      page.getByRole('button', { name: 'Baixar meus dados' }),
    )
    await page.getByRole('button', { name: 'Excluir minha conta' }).click()
    await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Excluir minha conta' }))

    // The sign-in again dialog, asked for by the API's own answer (the sign-in is seconds old).
    await stubFirstReauthRequired(page, /\/v1\/me\/deletion$/, 'POST')
    await page
      .getByRole('dialog', { name: 'Excluir minha conta' })
      .getByRole('button', { name: 'Excluir minha conta' })
      .click()
    await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Confirme que é você' }))
    await page.keyboard.press('Escape')

    // Leo's account waits to be deleted: the pending screen replaces his app.
    await youth.goto('/mais/privacidade')
    await youth.getByRole('button', { name: 'Excluir minha conta' }).click()
    await youth
      .getByRole('dialog', { name: 'Excluir minha conta' })
      .getByRole('button', { name: 'Excluir minha conta' })
      .click()
    await expectNoViolations(
      youth,
      'Sua conta será excluída em',
      youth.getByRole('button', { name: 'Cancelar exclusão' }),
    )
  })
})

test('the Plan and Portrait screens meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await recordExpense(page, '1234', '🛒 Mercado')
  await waitForQueueToEmpty(page)

  await page.goto('/mais/plano')
  await expectNoViolations(
    page,
    'Plano',
    page.getByRole('button', { name: 'Ser Família Fundadora' }),
  )

  await page.goto('/painel/retrato')
  await expectNoViolations(page, 'Retrato do mês', page.getByRole('img', { name: /^Retrato de / }))
})

test('Recorrências, Previstos and the Tags tab meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)

  // A tagged expense gives the Tags tab a tag to list.
  await page.goto('/lancar')
  await typeAmount(page, '1234')
  await page.getByText('🛒 Mercado', { exact: true }).click()
  await addTagAndMethod(page, 'Pix', 'Escola')
  await expectNoViolationsOpen(page, page.getByRole('combobox', { name: 'Tags' }))
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(page).toHaveURL('/inicio')

  await createRule(page, { description: 'Aluguel', amount: '1500,00', category: '🛒 Mercado' })
  await expectNoViolations(
    page,
    'Recorrências',
    page.getByRole('main').getByRole('listitem').filter({ hasText: 'Aluguel' }),
  )
  await page.getByRole('button', { name: 'Nova recorrência' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Nova recorrência' }))
  await page.keyboard.press('Escape')

  await page.goto('/lancamentos')
  await expectNoViolations(
    page,
    'Lançamentos',
    page.getByRole('region', { name: 'Previstos' }).getByRole('listitem').first(),
  )

  await page.goto('/mais/categorias')
  await page.getByRole('tab', { name: 'Tags' }).click()
  await expectNoViolations(
    page,
    'Categorias',
    page.getByRole('main').getByRole('listitem').filter({ hasText: 'Escola' }),
  )
  await page.getByRole('button', { name: 'Renomear Escola' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Renomear Escola' }))
})

test('the indicators screens and the robot page meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await page.goto('/mais/modulos')
  await page.getByRole('switch', { name: 'Indicadores' }).click()
  await expect(page.getByRole('switch', { name: 'Indicadores' })).toHaveAttribute(
    'aria-checked',
    'true',
  )

  // Reached through Mais, as a person does: a reload right after the switch could still read the
  // persisted module list from before it. The startup collection runs a few seconds after the API
  // is up, so the data may take a moment.
  await page.goto('/mais')
  await page.getByRole('link', { name: 'Indicadores' }).click()
  await expectNoViolations(
    page,
    'Indicadores',
    page.getByRole('main').getByText('15,00% a.a.').first(),
  )

  await page.getByRole('link', { name: 'Calcular rendimento real' }).click()
  await expectNoViolations(
    page,
    'Rendimento real',
    page.getByRole('main').getByText('Fonte:', { exact: false }).first(),
  )
  await page.getByLabel('Rendimento ao ano (%)').fill('10')
  await expect(page.getByRole('main').getByText('5,77%', { exact: true })).toBeVisible()
  await expectNoViolations(
    page,
    'Rendimento real',
    page.getByRole('main').getByText('5,77%', { exact: true }),
  )

  await page.goto('/robo')
  await expectNoViolations(
    page,
    'Robô de indicadores do Liberdade',
    page.getByRole('heading', { level: 1 }),
  )
})

test('the planning screens and the home cards meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  // A limit, an expense inside it and a goal, so the screens and cards have content to check.
  await seedBudgetLimit(page, await familyMonth(page), 'Mercado', '100.00')
  await seedGoal(page, 'Viagem', '1000.00')
  await recordExpense(page, '8500', '🛒 Mercado')
  await waitForQueueToEmpty(page)

  await page.goto('/planejar')
  await expectNoViolations(page, 'Planejar', page.getByRole('link', { name: /^Orçamento/ }))

  await page.goto('/planejar/orcamento')
  await expectNoViolations(page, 'Orçamento', page.getByRole('button', { name: /Mercado/ }))
  await page.getByRole('button', { name: 'Definir limite' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Definir limite' }))
  await page.keyboard.press('Escape')

  await page.goto('/planejar/metas')
  await expectNoViolations(page, 'Metas', page.getByRole('meter', { name: 'Viagem' }))
  await page.getByRole('button', { name: /Viagem/ }).click()
  await expectNoViolationsOpen(page, page.getByRole('button', { name: 'Guardar', exact: true }))
  await page.keyboard.press('Escape')
  await page.getByRole('button', { name: 'Nova meta' }).click()
  await expectNoViolationsOpen(page, page.getByRole('dialog', { name: 'Nova meta' }))
  await page.keyboard.press('Escape')

  await page.goto('/planejar/reserva')
  await expectNoViolations(
    page,
    'Reserva',
    page.getByText('Quanto a família gasta por mês, mais ou menos?'),
  )

  // Início with every card of the planning module.
  await page.goto('/inicio')
  await expectNoViolations(
    page,
    'Início',
    page.getByRole('heading', { level: 2, name: 'Saldo previsto · estimativa' }),
  )
  await expect(page.getByRole('heading', { level: 2, name: 'Orçamento do mês' })).toBeVisible()
  await expect(page.getByRole('heading', { level: 2, name: 'Reserva de emergência' })).toBeVisible()
  await expect(page.getByRole('heading', { level: 2, name: 'Gastos do mês' })).toBeVisible()
})

test('the statement import meets WCAG 2.2 AA in both themes', async ({ page, request }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await buyFamilyPlan(page, request)

  // Right after the purchase, a fresh load can still read the free plan from the saved cache and
  // bounce to the list: load again until the import screen holds with its file field.
  const file = page.getByLabel('Arquivo do extrato')
  await expect(async () => {
    await page.goto('/lancamentos/importar')
    await expect(file).toBeVisible({ timeout: 3_000 })
    await expect(page).toHaveURL(/\/lancamentos\/importar$/)
  }).toPass({ timeout: 45_000 })
  await file.setInputFiles(
    fileURLToPath(new URL('../src/features/import/fixtures/ofx-sgml-1252.ofx', import.meta.url)),
  )
  await expectNoViolations(
    page,
    'Importar extrato',
    page.getByRole('list', { name: 'Confira os lançamentos' }),
  )

  // A CSV whose header says nothing known asks which column is which.
  await file.setInputFiles({
    name: 'extrato.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from('Quando;O que;Quanto;Outro\n03/11/2026;LOJA A;-45,90;1,00\n'),
  })
  await expectNoViolations(
    page,
    'Importar extrato',
    page.getByRole('heading', { level: 2, name: 'Quais colunas são quais?' }),
  )
})

test('Conquistas and the streak card meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)
  await recordExpense(page, '1234', '🛒 Mercado')
  await waitForQueueToEmpty(page)

  await page.goto('/inicio')
  await expectNoViolations(
    page,
    'Início',
    page.getByRole('heading', { level: 2, name: 'Sequência' }),
  )

  // One earned and the rest still ahead, so both lists have content.
  await page.goto('/mais/conquistas')
  await expectNoViolations(
    page,
    'Conquistas',
    page.getByRole('heading', { level: 2, name: 'Ganhas' }),
  )
  await expect(page.getByRole('heading', { level: 2, name: 'Próximas' })).toBeVisible()
})

test.describe('with the tips on', () => {
  test.use({ tips: true })

  test('an open tip and an open tour meet WCAG 2.2 AA in both themes', async ({ page }) => {
    await signInWithGoogle(page, newUser())
    await createFamily(page)
    await setModules(page, true)

    await page.goto('/lancamentos')
    await expectNoViolations(
      page,
      'Lançamentos',
      page.getByText('Todos os lançamentos do mês. Toque em um para editar ou excluir.'),
    )

    await page.goto('/mais/conquistas')
    await expectNoViolations(
      page,
      'Conquistas',
      page.getByRole('dialog', { name: /Sua sequência conta as semanas/ }),
    )
  })
})

test('the projects screens meet WCAG 2.2 AA in both themes', async ({ page }) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  // From the model, so the form and the project screen have example stamps, figures and steps.
  // Right after the modules change, a fresh load can still read the old modules from the cache
  // and bounce: load again until the start screen holds with its tracks.
  await expect(async () => {
    await page.goto('/mais/projetos/comecar')
    await expect(page.getByRole('button', { name: /^Culinária/ })).toBeVisible({ timeout: 3_000 })
    await expect(page).toHaveURL(/\/mais\/projetos\/comecar$/)
  }).toPass({ timeout: 45_000 })
  await expectNoViolations(
    page,
    'Começar um projeto',
    page.getByRole('button', { name: /^Culinária/ }),
  )
  await page.getByRole('button', { name: /^Culinária/ }).click()
  await page.getByRole('button', { name: 'Doces por encomenda', exact: true }).click()
  await page
    .getByRole('dialog', { name: 'Começar com o modelo' })
    .getByRole('button', { name: 'Criar projeto' })
    .click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)

  const figures = page.getByRole('region', { name: 'Prévia das contas' })
  await expectNoViolations(page, 'Editar projeto', figures.getByText(money('540,00')))

  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expectNoViolations(
    page,
    'Doces por encomenda',
    page.getByRole('heading', { level: 2, name: 'Passos' }),
  )

  await page.goto('/mais/projetos')
  await expectNoViolations(
    page,
    'Projetos',
    page.getByRole('link', { name: /Doces por encomenda/ }),
  )

  await page.goto('/mais/projetos/investimentos')
  await expectNoViolations(
    page,
    'Investimentos',
    page.getByText('Conteúdo educativo. Não é recomendação de investimento.'),
  )

  await page.goto('/mais/projetos/investimentos/simulador')
  await page.getByLabel('Valor inicial (R$)').fill('1000')
  await page.getByLabel('Aporte mensal (R$)').fill('100')
  await page.getByLabel('Prazo (anos, de 1 a 50)').fill('5')
  // The first row may come filled with an indicator or empty: either way, the person's own values win.
  await page.getByLabel('Nome do cenário 1').fill('Meu cenário')
  await page.getByLabel('Taxa ao ano (%) do cenário 1').fill('10')
  await page.getByRole('button', { name: 'Simular', exact: true }).click()
  await expect(page.getByRole('heading', { level: 2, name: 'Resultado' })).toBeVisible()
  await expectNoViolations(
    page,
    'Simulador de juros compostos',
    page.getByRole('region', { name: 'Meu cenário' }),
  )
})

test('the actual versus planned screen and the form with the project field meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  // Right after the modules change, a fresh load can still read the old modules from the cache
  // and bounce: load again until the start screen holds with its tracks.
  await expect(async () => {
    await page.goto('/mais/projetos/comecar')
    await expect(page.getByRole('button', { name: /^Culinária/ })).toBeVisible({ timeout: 3_000 })
    await expect(page).toHaveURL(/\/mais\/projetos\/comecar$/)
  }).toPass({ timeout: 45_000 })
  await page.getByRole('button', { name: /^Culinária/ }).click()
  await page.getByRole('button', { name: 'Doces por encomenda', exact: true }).click()
  await page
    .getByRole('dialog', { name: 'Começar com o modelo' })
    .getByRole('button', { name: 'Criar projeto' })
    .click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+\/editar$/)
  await page.getByRole('button', { name: 'Salvar', exact: true }).click()
  await expect(page).toHaveURL(/\/mais\/projetos\/[^/]+$/)
  const venturePage = page.url()

  // An expense marked with the project: the form shows the field, the screen has a month to show.
  const project = page.getByLabel('Projeto (opcional)')
  await expect(async () => {
    await page.goto('/lancar')
    await expect(project).toBeVisible({ timeout: 3_000 })
  }).toPass({ timeout: 45_000 })
  await typeAmount(page, '80000')
  await page.getByText('🛒 Mercado', { exact: true }).click()
  await project.selectOption({ label: 'Doces por encomenda' })
  await expectNoViolations(page, 'Novo gasto', project)
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(page).toHaveURL('/inicio')

  await page.goto(`${venturePage}/real`)
  await expectNoViolations(
    page,
    'Real vs. planejado',
    page.getByRole('table', { name: 'Real e previsto, mês a mês' }),
  )
})

test('the Feira list, the market card with the map notice and the location dialog meet WCAG 2.2 AA in both themes', async ({
  page,
  request,
}) => {
  // The notice is never accepted here, but nothing may reach Google or Meta even by mistake.
  await page
    .context()
    .route(/^https:\/\/([^/]+\.)?(google|instagram|cdninstagram|facebook)\.com\//, (route) =>
      route.abort(),
    )
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  // Billing is on here, and the Feira is a Família plan feature.
  await buyFamilyPlan(page, request)
  await setModules(page, true)

  // Right after the plan and the modules change, a fresh load can still read the old ones from the
  // cache and bounce: load again until the Feira holds with its location dialog and address option.
  const chooser = page.getByRole('dialog', { name: 'Onde procurar mercados?' })
  await expect(async () => {
    await page.goto('/mais/feira')
    await expect(chooser.getByRole('radio', { name: 'Digitar um endereço' })).toBeVisible({
      timeout: 3_000,
    })
    await expect(page).toHaveURL(/\/mais\/feira$/)
  }).toPass({ timeout: 45_000 })
  await expectNoViolationsOpen(page, chooser)

  await chooser.getByRole('radio', { name: 'Digitar um endereço' }).check()
  await chooser.getByLabel('Endereço', { exact: true }).fill('Rua Exemplo')
  await chooser.getByRole('button', { name: 'Buscar', exact: true }).click()
  await chooser.getByRole('radio', { name: 'Bairro Exemplo, Cidade Exemplo' }).check()
  await expectNoViolationsOpen(
    page,
    chooser.getByRole('radio', { name: 'Bairro Exemplo, Cidade Exemplo' }),
  )
  await chooser.getByRole('button', { name: 'Continuar', exact: true }).click()

  const market = page.getByRole('link', { name: /Mercado Exemplo 3/ })
  await expectNoViolations(page, 'Feira', market)

  await market.click()
  await expect(page.getByRole('heading', { level: 1, name: 'Mercado Exemplo 3' })).toBeVisible()
  await page.getByRole('button', { name: 'Ver no mapa' }).click()
  await expectNoViolationsOpen(page, page.getByRole('alertdialog', { name: 'Mapa do Google' }))
})

test('the three receipt steps and the market card with prices meet WCAG 2.2 AA in both themes', async ({
  page,
  request,
}) => {
  const { chave, issuedOn } = freshReceipt()
  // Nothing may reach Google or Meta even by mistake while the Feira is open.
  await page
    .context()
    .route(/^https:\/\/([^/]+\.)?(google|instagram|cdninstagram|facebook)\.com\//, (route) =>
      route.abort(),
    )
  await openFeira(page, request)

  await openKeyField(page)
  await expectNoViolations(page, 'Registrar nota', page.getByLabel('Chave de 44 números'))

  await submitKey(page, chave)
  await expectMarketChoice(page)
  await expectNoViolations(
    page,
    'Registrar nota',
    page.getByRole('radio', { name: 'Outro mercado' }),
  )
  await chooseMarket(page, RECEIPT_MARKET)

  await fillItem(page, issuedOn)
  await expectNoViolations(page, 'Registrar nota', page.getByLabel('Preço da unidade'))

  await page.getByRole('button', { name: 'Gravar' }).click()
  await page.getByRole('link', { name: 'Ver o cartão do mercado' }).click()
  await expectNoViolations(
    page,
    RECEIPT_MARKET,
    page.getByRole('listitem').filter({ hasText: ITEM_NAME }),
  )
})

test('the products, the shopping list and the market comparison meet WCAG 2.2 AA in both themes', async ({
  page,
  request,
}) => {
  test.setTimeout(240_000)
  // Nothing may reach Google or Meta even by mistake while the Feira is open.
  await page
    .context()
    .route(/^https:\/\/([^/]+\.)?(google|instagram|cdninstagram|facebook)\.com\//, (route) =>
      route.abort(),
    )
  await openFeira(page, request)
  await registerReceipt(page, RECEIPT_MARKET, [
    { name: ITEM_NAME, price: '4,99' },
    { name: RICE_NAME, price: '25,90' },
  ])
  await registerReceipt(page, SECOND_MARKET, [{ name: ITEM_NAME, price: '4,99' }])

  // The list, with one item ticked so "Pegos" is on the screen too.
  await page.goto('/mais/feira/lista')
  await addToList(page, ITEM_NAME)
  await addToList(page, RICE_NAME)
  await page.getByRole('checkbox', { name: `Marcar ${RICE_NAME}`, exact: true }).click()
  await expectNoViolations(page, 'Lista de compras', page.getByRole('region', { name: 'Pegos' }))

  // The comparison, with both markets chosen and the rice missing at the second.
  await page.getByRole('link', { name: 'Comparar mercados' }).click()
  await expectNoViolations(page, 'Comparar mercados', page.getByRole('list', { name: 'Totais' }))

  // The products, with a pair that may be one.
  await page.goto('/mais/feira/lista')
  await addToList(page, 'Leite Exemplo Integral 1 L')
  await page.goto('/mais/feira/produtos')
  await expectNoViolations(
    page,
    'Produtos',
    page.getByRole('button', { name: 'Juntar', exact: true }),
  )
})

test('the learn screens and compound simulator meet WCAG 2.2 AA in both themes', async ({
  page,
}) => {
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await setModules(page, true)

  await page.goto('/mais/aprender')
  await expectNoViolations(
    page,
    'Aprender',
    page.getByRole('link', { name: /Organizar o mês sem aperto/ }),
  )

  await page.goto('/mais/aprender/trilhas/renda-fixa-basico')
  await expectNoViolations(
    page,
    'Primeiros passos em renda fixa',
    page.getByRole('button', { name: 'Marcar como feita' }).first(),
  )

  await page.goto('/mais/aprender/referencias')
  await expectNoViolations(
    page,
    'Referências oficiais',
    page.locator('main ul li a[href^="https://"]').first(),
  )

  await page.goto('/mais/aprender/glossario')
  await expectNoViolations(page, 'Glossário', page.getByLabel('Buscar termo ou explicação'))

  await page.goto('/mais/aprender/simuladores/compound')
  await expect(
    page.getByRole('heading', { level: 1, name: 'Juros compostos e tempo' }),
  ).toBeVisible()
  await page.getByLabel('Taxa anual (% a.a.)').fill('10,00')
  await page.getByRole('button', { name: 'Simular' }).click()
  await expectNoViolations(
    page,
    'Juros compostos e tempo',
    page.getByRole('table', { name: 'Evolução ano a ano dos juros compostos' }),
  )
})

test('the builder screens meet WCAG 2.2 AA in both themes', async ({ page, request }) => {
  test.setTimeout(240_000)
  await signInWithGoogle(page, newUser())
  await createFamily(page)
  await buyFamilyPlan(page, request)
  await setModules(page, true)

  await page.goto('/mais/construtor')
  await expectNoViolations(
    page,
    'Construtor',
    page.getByRole('link', { name: 'Ver modelos prontos' }),
  )

  await page.goto('/mais/construtor/modelos')
  await expectNoViolations(
    page,
    'Modelos prontos',
    page.getByRole('button', { name: 'Usar modelo' }).first(),
  )

  const templateCard = page
    .locator('main ul > li')
    .filter({ hasText: 'Rateio de despesas da casa' })
  await templateCard.getByRole('button', { name: 'Usar modelo' }).click()
  await expect(
    page.getByRole('heading', { level: 1, name: 'Rateio de despesas da casa' }),
  ).toBeVisible()

  // Connect one variable to an official indicator so Disclaimer + SourceStamp + EChart + table are all audited.
  await page.getByRole('button', { name: 'Adicionar variável' }).click()
  await page.getByRole('button', { name: 'Conectar dado' }).last().click()
  const sourceSelect = page.getByLabel('Fonte conectada')
  await expect(sourceSelect).toBeEnabled()
  await sourceSelect.selectOption('INDICATOR_SELIC_TARGET')
  await page.getByRole('button', { name: 'Salvar' }).click()
  await expect(page.getByText('Alterações salvas.')).toBeVisible()

  await expectNoViolations(
    page,
    'Rateio de despesas da casa',
    page.getByRole('table', { name: 'Despesas por item' }),
  )
})
