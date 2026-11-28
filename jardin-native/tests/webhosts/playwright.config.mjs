// Tests des pages hôtes de l'APK (Chromium headless + pont JardinHost simulé). Lancement : `npm run test:webhosts` (racine du dépôt).
import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: '.',
  testMatch: '*.spec.mjs',
  workers: 1,
  fullyParallel: false,
  retries: 0,
  timeout: 120_000,
  expect: { timeout: 15_000 },
  reporter: [['list']],
  globalSetup: './global-setup.mjs',
  outputDir: './.results',
  use: {
    headless: true,
    actionTimeout: 15_000,
    launchOptions: {
      executablePath: process.env.PW_CHROMIUM_PATH || undefined,
      // WebGL logiciel (SwiftShader), comme jardin/tests/e2e/vue3d.spec.js
      args: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--enable-webgl'],
    },
  },
});
