import { expect, Page } from '@playwright/test';

/**
 * Nothing in the page may be wider than the screen (a sideways-scrolling row counts as its own box). Compared with
 * clientWidth: a phone browser zooms out to fit, so innerWidth grows with the page.
 */
export async function expectFits(page: Page) {
  await expect(page.locator('main h1, main h2').first()).toBeVisible();
  const tooWide = await page.evaluate(() =>
    [...document.querySelectorAll('mat-toolbar *, main *, footer *')]
      .filter((e) => {
        const r = e.getBoundingClientRect();
        return r.width > 0 && r.right > document.documentElement.clientWidth + 1 && !e.closest('[data-testid="category-list"], mat-sidenav, .visually-hidden');
      })
      .map((e) => `${e.tagName}.${e.className}`)
      .slice(0, 3),
  );
  expect(tooWide).toEqual([]);
}
