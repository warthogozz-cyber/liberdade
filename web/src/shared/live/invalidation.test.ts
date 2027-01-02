import { describe, expect, it } from 'vitest'
import { invalidatesMe, invalidationPrefixes } from './invalidation'
import { builderKeys } from '@/shared/api/builder'
import { learnKeys } from '@/shared/api/learn'
import { marketsKeys } from '@/shared/api/markets'
import { venturesKeys } from '@/shared/api/ventures'

describe('invalidationPrefixes', () => {
  it.each([
    [
      'transaction',
      [
        ['transactions'],
        ['dashboard'],
        ['accounts'],
        ['tags'],
        ['planning'],
        ['gamification'],
        ['ventures'],
        ['builder', 'binding-sources'],
      ],
    ],
    [
      'account',
      [
        ['accounts'],
        ['transactions'],
        ['dashboard'],
        ['planning'],
        ['gamification'],
        ['builder', 'binding-sources'],
      ],
    ],
    ['achievement', [['gamification']]],
    ['category', [['categories'], ['transactions'], ['dashboard'], ['planning']]],
    ['tag', [['tags'], ['transactions']]],
    ['rule', [['recurring-rules'], ['transactions'], ['planning']]],
    ['budget', [['planning', 'budgets']]],
    ['goal', [['planning', 'goals']]],
    [
      'reserve',
      [
        ['planning', 'reserve'],
        ['planning', 'projection'],
        ['builder', 'binding-sources'],
      ],
    ],
    ['members', [['members'], ['invitations'], ['accounts']]],
    ['modules', [['modules'], ['planning'], ['ventures'], ['learn'], ['builder']]],
    ['learn-progress', [['learn']]],
    ['builder', [['builder']]],
    ['unknown', [[]]],
  ])('mapsEveryEntity: %s', (entity, expected) => {
    expect(invalidationPrefixes(entity)).toEqual(expected)
  })
})

describe('invalidatesMe', () => {
  it('refreshesTheSignedInMemberOnMembersOnly', () => {
    expect(invalidatesMe('members')).toBe(true)
    expect(invalidatesMe('transaction')).toBe(false)
    expect(invalidatesMe('unknown')).toBe(false)
  })
})

describe('ventures', () => {
  it('ventureInvalidatesVentures', () => {
    expect(invalidationPrefixes('venture')).toEqual([['ventures']])
    // The prefix is written out in invalidation.ts: it must stay the family-key tail of `all`.
    expect(venturesKeys.all('ws1').slice(2)).toEqual(['ventures'])
    expect(invalidationPrefixes('modules')).toContainEqual(['ventures'])
  })

  it('transactionInvalidatesVentures', () => {
    expect(invalidationPrefixes('transaction')).toContainEqual(['ventures'])
  })
})

describe('learn', () => {
  it('learnProgressInvalidatesLearn', () => {
    expect(invalidationPrefixes('learn-progress')).toEqual([['learn']])
    // The prefixes are written out in invalidation.ts: they must stay the family-key tails of learnKeys.
    expect(learnKeys.all('ws1').slice(2)).toEqual(['learn'])
    expect(learnKeys.prefill('ws1').slice(2)).toEqual(['learn', 'prefill'])
    expect(invalidationPrefixes('modules')).toContainEqual(['learn'])
    expect(invalidationPrefixes('shopping-list')).toContainEqual(['learn', 'prefill'])
  })
})

describe('builder', () => {
  it('builderNoticeInvalidatesBuilder', () => {
    expect(invalidationPrefixes('builder')).toEqual([['builder']])
    // The prefixes are written out in invalidation.ts: they must stay the family-key tails of builderKeys.
    expect(builderKeys.all('ws1').slice(2)).toEqual(['builder'])
    expect(builderKeys.bindingSources('ws1').slice(2)).toEqual(['builder', 'binding-sources'])
    expect(invalidationPrefixes('modules')).toContainEqual(['builder'])
    expect(invalidationPrefixes('transaction')).toContainEqual(['builder', 'binding-sources'])
    expect(invalidationPrefixes('account')).toContainEqual(['builder', 'binding-sources'])
    expect(invalidationPrefixes('reserve')).toContainEqual(['builder', 'binding-sources'])
  })
})

describe('shoppingList', () => {
  it('shoppingListInvalidatesListCompareProductsPricesAndLearnPrefill', () => {
    expect(invalidationPrefixes('shopping-list')).toEqual([
      ['markets', 'list'],
      ['markets', 'compare'],
      ['markets', 'products'],
      ['markets', 'prices'],
      ['learn', 'prefill'],
    ])
  })

  it('prefixesMatchTheRealMarketsKeys', () => {
    // The prefixes are written out in invalidation.ts: each must be the start of the real key, after `['ws', ws]`.
    const keys = [
      marketsKeys.list('ws1'),
      marketsKeys.compare('ws1', ['a', 'b']),
      marketsKeys.productsOverview('ws1'),
      marketsKeys.products('ws1', 'leite'),
      marketsKeys.prices('ws1', 'osm-node-1'),
      marketsKeys.productHistory('ws1', 'prod-1', '12m'),
      marketsKeys.inflation('ws1'),
    ]
    const prefixes = invalidationPrefixes('shopping-list')
    for (const key of keys) {
      const tail = key.slice(2)
      expect(prefixes.some((prefix) => prefix.every((part, i) => tail[i] === part))).toBe(true)
    }
    expect(marketsKeys.list('ws1')).toEqual(['ws', 'ws1', 'markets', 'list'])
    expect(marketsKeys.compare('ws1', ['a'])).toEqual(['ws', 'ws1', 'markets', 'compare', ['a']])
    // The overview sits under `products` but never equals a text search key.
    expect(marketsKeys.productsOverview('ws1')).toEqual([
      'ws',
      'ws1',
      'markets',
      'products',
      { view: 'overview' },
    ])
    expect(marketsKeys.productsOverview('ws1')).not.toEqual(marketsKeys.products('ws1', ''))
  })
})
