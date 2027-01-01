import {
  chooseMarket,
  fillItem,
  freshReceipt,
  ITEM_NAME,
  openFeira,
  openKeyField,
  RECEIPT_MARKET,
  submitKey,
} from './receipts.ts'
import { expect, money, NO_SERVICE_WORKER, test } from './support.ts'

// The service worker could answer a request before the routes below see it; blocked, every request
// goes through them.
test.use(NO_SERVICE_WORKER)

/** Only the app, its API, the mock OAuth2 server and the stubbed checkout host run locally; anything else would leave. */
const isOutside = (url: string): boolean => {
  const parsed = new URL(url)
  // data: and blob: URLs have no host and never leave the page.
  return (
    /^(https?|wss?):$/.test(parsed.protocol) &&
    parsed.hostname !== 'localhost' &&
    parsed.hostname !== '127.0.0.1' &&
    parsed.hostname !== 'checkout.e2e.test'
  )
}

test('registerReceiptByHand: a typed key becomes prices on the market card, once', async ({
  page,
  request,
}) => {
  // Record every request from the start (sign-in and Feira load included) and abort other hosts, so
  // nothing real leaves in this test. Only those are routed: passing every request through the test
  // as well slowed WebKit past the assertions' wait.
  const seen: { url: string; fromMockOauth: boolean }[] = []
  page.on('request', (each) =>
    seen.push({
      url: each.url(),
      fromMockOauth: each.frame().url().startsWith('http://127.0.0.1:8090/'),
    }),
  )
  await page.context().route(
    (url) => isOutside(url.href),
    (route) => route.abort(),
  )

  const { chave, issuedOn, shownOn } = freshReceipt()
  await openFeira(page, request)

  // 1-2. The key, typed.
  await openKeyField(page)
  await submitKey(page, chave)

  // 3. The market is not found: pick one of the fake ones.
  await chooseMarket(page, RECEIPT_MARKET)

  // 4. A new item, saved, and the closing sentence.
  await fillItem(page, issuedOn)
  await page.getByRole('button', { name: 'Gravar' }).click()
  await expect(
    page.getByText('Preços registrados. A nota não vira um gasto; para lançar, use Lançar.'),
  ).toBeVisible()

  // 5. The card shows the price and the day.
  await page.getByRole('link', { name: 'Ver o cartão do mercado' }).click()
  await expect(page.getByRole('heading', { level: 1, name: RECEIPT_MARKET })).toBeVisible()
  const line = page.getByRole('listitem').filter({ hasText: ITEM_NAME })
  await expect(line).toBeVisible()
  await expect(line).toContainText(money('4,99'))
  await expect(line).toContainText(shownOn)

  // 6. The same key again is refused at the first step.
  await page.getByRole('link', { name: 'Voltar para a Feira' }).click()
  await openKeyField(page)
  await submitKey(page, chave)
  await expect(page.getByText('Esta nota já foi registrada.')).toBeVisible()

  // 7. Nothing left the app (ignoring mock-oauth2-server's own stylesheet, already aborted), and the key never travelled in an address.
  expect(seen.length).toBeGreaterThan(0)
  expect(
    seen
      .filter((each) => !each.fromMockOauth)
      .map((each) => each.url)
      .filter(isOutside),
  ).toEqual([])
  expect(seen.some((each) => each.url.includes(chave))).toBe(false)
})
