import { test as base, expect, Browser } from '@playwright/test';
import { Api } from './api';
import { Role } from './accounts';

type Fixtures = { baseApi: string; manager: Api; employee: Api; anon: Api };

export const test = base.extend<Fixtures>({
  baseApi: async ({ baseURL }, use) => use(baseURL!),
  manager: async ({ baseURL }, use) => { const a = await Api.as(baseURL!, 'manager'); await use(a); await a.dispose(); },
  employee: async ({ baseURL }, use) => { const a = await Api.as(baseURL!, 'employee'); await use(a); await a.dispose(); },
  anon: async ({ baseURL }, use) => { const a = await Api.anonymous(baseURL!); await use(a); await a.dispose(); },
});
export { expect };

/** Browser page already logged in as a seeded role (storageState from the setup project). */
export async function pageAs(browser: Browser, role: Role) {
  const context = await browser.newContext({ storageState: `.auth/${role}.json` });
  return { context, page: await context.newPage() };
}

/** Makes a page act as the given account without touching the login form (token + user into localStorage). */
export async function loginViaApi(page: import('@playwright/test').Page, email: string, password: string, baseURL: string) {
  const r = await page.request.post(`${baseURL}/api/auth/login`, { data: { email, password } });
  const body = await r.json();
  await page.addInitScript(([t, u]) => {
    localStorage.setItem('store.token', t);
    localStorage.setItem('store.user', u);
  }, [body.token, JSON.stringify(body.user)] as [string, string]);
}
