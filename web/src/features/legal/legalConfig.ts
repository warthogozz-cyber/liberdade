import type { LegalText } from './legalText'
import { privacy202611 } from './texts/privacy-2026-11'
import { privacy2026111 } from './texts/privacy-2026-11.1'
import { privacy2026112 } from './texts/privacy-2026-11.2'
import { privacy2026113 } from './texts/privacy-2026-11.3'
import { privacy2026114 } from './texts/privacy-2026-11.4'
import { privacy2026115 } from './texts/privacy-2026-11.5'
import { privacy2026116 } from './texts/privacy-2026-11.6'
import { privacy2026117 } from './texts/privacy-2026-11.7'
import { privacy2026118 } from './texts/privacy-2026-11.8'
import { privacy202612 } from './texts/privacy-2026-12'
import { privacy2026121 } from './texts/privacy-2026-12.1'
import { privacy2026122 } from './texts/privacy-2026-12.2'
import { privacy2026123 } from './texts/privacy-2026-12.3'
import { privacy2026124 } from './texts/privacy-2026-12.4'
import { privacy2026125 } from './texts/privacy-2026-12.5'
import { privacy2026126 } from './texts/privacy-2026-12.6'
import { privacy2026127 } from './texts/privacy-2026-12.7'
import { privacy2026128 } from './texts/privacy-2026-12.8'
import { terms202611 } from './texts/terms-2026-11'
import { terms202612 } from './texts/terms-2026-12'

const DEFAULT_CONTROLLER = 'o mantenedor do projeto Liberdade'
const DEFAULT_CONTACT = 'privacidade@liberdadefamilia.com.br'
// Neutral until the maintainer fills them in, a go-live must-do before billing goes on in production.
const DEFAULT_DOCUMENT = 'CPF ou CNPJ a informar'
const DEFAULT_ADDRESS = 'local a informar'

/** An unset or blank build variable falls back to the default. */
function orDefault(value: string | undefined, fallback: string): string {
  const trimmed = value?.trim()
  return trimmed ? trimmed : fallback
}

/**
 * Who answers for the data and how to reach them, plus every version of the two documents the API
 * may put in force (`LegalDocuments.java`). Which one is in force comes from `GET /v1/legal/current`;
 * without an answer, the pages show `latest`. Only the legal routes import this file, so the texts
 * stay out of the initial load. The controller, who also sells the plan, its CPF or CNPJ, its address
 * and the contact come from the build (`VITE_PRIVACY_CONTROLLER`, `VITE_PRIVACY_CONTROLLER_DOCUMENT`,
 * `VITE_PRIVACY_CONTROLLER_ADDRESS`, `VITE_PRIVACY_CONTACT`), read when asked so a test can change
 * them. The terms name the seller with them (Decreto 7.962/2013, art. 2º).
 */
export const legalConfig = {
  get controllerName(): string {
    return orDefault(import.meta.env.VITE_PRIVACY_CONTROLLER, DEFAULT_CONTROLLER)
  },
  get controllerDocument(): string {
    return orDefault(import.meta.env.VITE_PRIVACY_CONTROLLER_DOCUMENT, DEFAULT_DOCUMENT)
  },
  get controllerAddress(): string {
    return orDefault(import.meta.env.VITE_PRIVACY_CONTROLLER_ADDRESS, DEFAULT_ADDRESS)
  },
  get contactEmail(): string {
    return orDefault(import.meta.env.VITE_PRIVACY_CONTACT, DEFAULT_CONTACT)
  },
  texts: {
    'terms-2026-11': terms202611,
    'terms-2026-12': terms202612,
    'privacy-2026-11': privacy202611,
    'privacy-2026-11.1': privacy2026111,
    'privacy-2026-11.2': privacy2026112,
    'privacy-2026-11.3': privacy2026113,
    'privacy-2026-11.4': privacy2026114,
    'privacy-2026-11.5': privacy2026115,
    'privacy-2026-11.6': privacy2026116,
    'privacy-2026-11.7': privacy2026117,
    'privacy-2026-11.8': privacy2026118,
    'privacy-2026-12': privacy202612,
    'privacy-2026-12.1': privacy2026121,
    'privacy-2026-12.2': privacy2026122,
    'privacy-2026-12.3': privacy2026123,
    'privacy-2026-12.4': privacy2026124,
    'privacy-2026-12.5': privacy2026125,
    'privacy-2026-12.6': privacy2026126,
    'privacy-2026-12.7': privacy2026127,
    'privacy-2026-12.8': privacy2026128,
  } as Record<string, LegalText>,
  latest: { terms: 'terms-2026-12', privacy: 'privacy-2026-12.8' },
}

/** The text of `version`, or the latest one of its kind when this build does not know it. */
export function legalText(version: string, fallback: string): { version: string; text: LegalText } {
  if (Object.hasOwn(legalConfig.texts, version)) {
    return { version, text: legalConfig.texts[version] }
  }
  return { version: fallback, text: legalConfig.texts[fallback] }
}
