import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { evaluateBoard } from './evaluator';
import type { BoardDefinition, ErrorCode } from './types';

interface ExpectedCell {
  raw?: string | null;
  formatted?: string | null;
  error?: ErrorCode | null;
}

interface ParityCase {
  id: string;
  description: string;
  definition: BoardDefinition;
  expectedVariables?: Record<string, ExpectedCell>;
  expectedSummaries?: Record<string, ExpectedCell>;
  expectedTableCells?: Record<string, Record<string, Record<string, ExpectedCell>>>;
  expectedCycleNodes?: string[];
  expectedHasErrors?: boolean;
}

interface ParityFixture {
  version: number;
  cases: ParityCase[];
}

const fixturePath = resolve(__dirname, '../../../../../docs/fixtures/builder-parity.json');
const fixture = JSON.parse(readFileSync(fixturePath, 'utf-8')) as ParityFixture;

describe('Java <-> TS builder parity fixture', () => {
  it('matchesAllSharedParityCasesWithJava', () => {
    expect(fixture.cases.length).toBeGreaterThanOrEqual(40);

    for (const c of fixture.cases) {
      const result = evaluateBoard(c.definition);

      if (c.expectedHasErrors !== undefined) {
        expect(result.hasErrors, `${c.id}: hasErrors`).toBe(c.expectedHasErrors);
      }
      if (c.expectedCycleNodes !== undefined) {
        expect(new Set(result.cycleNodes), `${c.id}: cycleNodes`).toEqual(
          new Set(c.expectedCycleNodes),
        );
      }
      if (c.expectedVariables) {
        for (const [slug, expected] of Object.entries(c.expectedVariables)) {
          const actual = result.variables[slug];
          expect(actual, `${c.id}: variable ${slug}`).toBeDefined();
          if (expected.formatted !== undefined) {
            expect(actual.formatted, `${c.id}: var ${slug} formatted`).toBe(expected.formatted);
          }
          if (expected.raw !== undefined) {
            expect(actual.raw, `${c.id}: var ${slug} raw`).toBe(expected.raw);
          }
          if (expected.error !== undefined) {
            expect(actual.error?.code ?? null, `${c.id}: var ${slug} error`).toBe(expected.error);
          }
        }
      }
      if (c.expectedSummaries) {
        for (const [slug, expected] of Object.entries(c.expectedSummaries)) {
          const actual = result.summaries[slug];
          expect(actual, `${c.id}: summary ${slug}`).toBeDefined();
          if (expected.formatted !== undefined) {
            expect(actual.formatted, `${c.id}: summary ${slug} formatted`).toBe(expected.formatted);
          }
          if (expected.raw !== undefined) {
            expect(actual.raw, `${c.id}: summary ${slug} raw`).toBe(expected.raw);
          }
          if (expected.error !== undefined) {
            expect(actual.error?.code ?? null, `${c.id}: summary ${slug} error`).toBe(
              expected.error,
            );
          }
        }
      }
      if (c.expectedTableCells) {
        for (const [tableSlug, rows] of Object.entries(c.expectedTableCells)) {
          const actualTable = result.tables[tableSlug];
          expect(actualTable, `${c.id}: table ${tableSlug}`).toBeDefined();
          for (const [rowId, cols] of Object.entries(rows)) {
            const actualRow = actualTable.rows[rowId];
            expect(actualRow, `${c.id}: table ${tableSlug} row ${rowId}`).toBeDefined();
            for (const [colSlug, expected] of Object.entries(cols)) {
              const actual = actualRow[colSlug];
              expect(actual, `${c.id}: ${tableSlug}.${rowId}.${colSlug}`).toBeDefined();
              if (expected.formatted !== undefined) {
                expect(actual.formatted, `${c.id}: ${tableSlug}.${rowId}.${colSlug} formatted`).toBe(
                  expected.formatted,
                );
              }
              if (expected.raw !== undefined) {
                expect(actual.raw, `${c.id}: ${tableSlug}.${rowId}.${colSlug} raw`).toBe(
                  expected.raw,
                );
              }
              if (expected.error !== undefined) {
                expect(
                  actual.error?.code ?? null,
                  `${c.id}: ${tableSlug}.${rowId}.${colSlug} error`,
                ).toBe(expected.error);
              }
            }
          }
        }
      }
    }
  });
});
