import { describe, expect, it } from 'vitest'
import { LOSS } from '@/shared/help/testing/copyRules'
import { builderMessages } from './messages.pt-BR'

const CVM_ADVICE =
  /compre agora|recomendamos|melhor investimento|aplique em|invista em|rentabilidade garantida/i

describe('builder copy rules', () => {
  it('containsZeroLossOrCvmAdviceWords', () => {
    for (const [id, text] of Object.entries(builderMessages)) {
      expect(text, id).not.toMatch(LOSS)
      expect(text, id).not.toMatch(CVM_ADVICE)
    }
  })
})
