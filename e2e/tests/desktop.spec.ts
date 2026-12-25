import { test, expect } from '../support/fixtures';
import { expectFits } from '../support/fits';

/** width, height, expected root font size and content width: unchanged up to 1920 px, growing after that. */
const SCREENS = [
  [1024, 768, 16, 1024],
  [1366, 768, 16, 1200],
  [1920, 1080, 16, 1200],
  [2560, 1440, 18.67, 1776],
  [3440, 1440, 19.38, 2568],
  [3840, 2160, 24, 2928],
] as const;

for (const [width, height, font, content] of SCREENS) {
  test(`the layout suits a ${width}x${height} screen`, async ({ page }) => {
    await page.setViewportSize({ width, height });
    for (const path of ['/', '/products', '/login']) {
      await page.goto(path);
      await expectFits(page);
    }
    await page.goto('/products');
    await expect(page.getByTestId('product-name').first()).toBeVisible();
    const m = await page.evaluate(() => {
      const search = document.querySelector('.search')!.getBoundingClientRect();
      return {
        font: parseFloat(getComputedStyle(document.documentElement).fontSize),
        content: document.querySelector('main')!.getBoundingClientRect().width,
        contentLeft: document.querySelector('main h1')!.getBoundingClientRect().x,
        barLeft: document.querySelector('.title')!.getBoundingClientRect().x,
        footerLeft: document.querySelector('.footer a')!.getBoundingClientRect().x,
        searchCentre: search.x + search.width / 2,
        button: document.querySelector('[data-testid="add-to-cart"]')!.getBoundingClientRect().height,
      };
    });
    expect(Math.abs(m.font - font)).toBeLessThan(0.1);
    expect(Math.abs(m.content - content)).toBeLessThan(2);
    expect(Math.abs(m.searchCentre - width / 2)).toBeLessThan(5);
    if (width >= 2560) {
      // the top bar and the footer start where the content starts
      expect(Math.abs(m.barLeft - m.contentLeft)).toBeLessThan(5);
      expect(Math.abs(m.footerLeft - m.contentLeft)).toBeLessThan(5);
    }
    expect(Math.abs(m.button - 2.5 * m.font)).toBeLessThan(1); // Material's boxes grow with the text
  });
}
