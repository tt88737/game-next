#!/usr/bin/env node
/**
 * 白标 Android APK 参数化构建脚本（Capacitor）
 * 用法：
 *   node scripts/build-client-apk.mjs --site-name "RoyalWin" --app-id "com.royalwin.app" --api-base-url "https://api.royalwin.com" [--dry-run]
 */
import fs from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..');
const h5Dir = path.join(repoRoot, 'h5-web');
const capConfigPath = path.join(h5Dir, 'capacitor.config.ts');

function parseArgs(argv) {
  const args = {};
  for (let i = 0; i < argv.length; i += 1) {
    const token = argv[i];
    if (token === '--dry-run') {
      args.dryRun = true;
    } else if (token.startsWith('--') && i + 1 < argv.length) {
      args[token.slice(2)] = argv[i + 1];
      i += 1;
    }
  }
  return args;
}

const args = parseArgs(process.argv.slice(2));
const siteName = (args['site-name'] || 'Game Next').trim();
const appId = (args['app-id'] || 'com.gamenext.h5').trim();
const apiBaseUrl = (args['api-base-url'] || '').trim();
const dryRun = Boolean(args.dryRun);

if (!/^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/.test(appId)) {
  console.error(`[ERROR] 非法 app-id（须为反向域名格式如 com.royalwin.app）：${appId}`);
  process.exit(1);
}
if (apiBaseUrl && !/^https?:\/\/.+/.test(apiBaseUrl)) {
  console.error(`[ERROR] 非法 api-base-url：${apiBaseUrl}`);
  process.exit(1);
}

const generatedCapConfig = `import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: ${JSON.stringify(appId)},
  appName: ${JSON.stringify(siteName)},
  webDir: 'dist',
  server: {
    androidScheme: 'https',
  },
};

export default config;
`;

if (dryRun) {
  console.log('[DRY-RUN] 白标 APK 构建参数校验通过：');
  console.log(`  siteName: ${siteName}`);
  console.log(`  appId: ${appId}`);
  console.log(`  apiBaseUrl: ${apiBaseUrl || '(使用默认 /api/v1 同源代理)'}`);
  console.log(`  capConfigTarget: ${capConfigPath}`);
  console.log('--- 将写入的 capacitor.config.ts 预览 ---');
  console.log(generatedCapConfig);
  process.exit(0);
}

const originalCapConfig = fs.readFileSync(capConfigPath, 'utf8');
try {
  fs.writeFileSync(capConfigPath, generatedCapConfig, 'utf8');
  console.log(`[INFO] 已临时写入白标配置: appId=${appId}, appName=${siteName}`);
  const env = { ...process.env };
  if (apiBaseUrl) {
    env.VITE_API_BASE_URL = apiBaseUrl.replace(/\/+$/, '') + '/api/v1';
  }
  execSync('node node_modules/vite/bin/vite.js build', { cwd: h5Dir, stdio: 'inherit', env });
  execSync('npx cap sync android', { cwd: h5Dir, stdio: 'inherit', env });
  console.log('[OK] H5 构建与 Capacitor Android 同步完成。请进入 h5-web/android 执行 ./gradlew assembleRelease 签出正式 APK。');
} finally {
  fs.writeFileSync(capConfigPath, originalCapConfig, 'utf8');
  console.log('[INFO] 已自动还原默认 capacitor.config.ts');
}
