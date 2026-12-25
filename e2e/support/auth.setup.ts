import { test as setup, request } from '@playwright/test';
import * as fs from 'fs';
import { ACCOUNTS, Role } from './accounts';

// Logs in each role through the API and stores token+user in localStorage (keys store.token, store.user).
setup('save storageState per role', async ({ baseURL }) => {
  fs.mkdirSync('.auth', { recursive: true });
  const origin = new URL(baseURL!).origin;
  const ctx = await request.newContext({ baseURL });
  for (const role of Object.keys(ACCOUNTS) as Role[]) {
    const { email, password } = ACCOUNTS[role];
    const res = await ctx.post('/api/auth/login', { data: { email, password } });
    if (!res.ok()) throw new Error(`login ${email} failed: ${res.status()}`);
    const body = await res.json();
    fs.writeFileSync(
      `.auth/${role}.json`,
      JSON.stringify({
        cookies: [],
        origins: [{
          origin,
          localStorage: [
            { name: 'store.token', value: body.token },
            { name: 'store.user', value: JSON.stringify(body.user) },
          ],
        }],
      }),
    );
  }
  await ctx.dispose();
});
