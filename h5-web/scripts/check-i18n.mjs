import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import ts from 'typescript';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');
const SRC_DIR = path.join(ROOT, 'src');
const I18N_DIR = path.join(SRC_DIR, 'shared', 'i18n');

const LOCALES = [
  { code: 'zh-CN', file: 'zh-CN.ts', exportName: 'zhCN' },
  { code: 'en-US', file: 'en-US.ts', exportName: 'enUS' },
  { code: 'pt-BR', file: 'pt-BR.ts', exportName: 'ptBR' },
  { code: 'vi-VN', file: 'vi-VN.ts', exportName: 'viVN' },
  { code: 'hi-IN', file: 'hi-IN.ts', exportName: 'hiIN' },
];

function loadLocaleDict(file, exportName) {
  const fullPath = path.join(I18N_DIR, file);
  const source = fs.readFileSync(fullPath, 'utf8');
  const transpiled = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
    },
  }).outputText;
  const mod = { exports: {} };
  const fn = new Function('exports', 'module', transpiled);
  fn(mod.exports, mod);
  const dict = mod.exports[exportName];
  if (!dict || typeof dict !== 'object') {
    throw new Error(`Failed to load export "${exportName}" from ${file}`);
  }
  return dict;
}

function flattenDict(obj, prefix = '', out = {}) {
  for (const [k, v] of Object.entries(obj)) {
    const key = prefix ? `${prefix}.${k}` : k;
    if (v && typeof v === 'object' && !Array.isArray(v)) {
      flattenDict(v, key, out);
    } else {
      out[key] = v;
    }
  }
  return out;
}

function extractPlaceholders(str) {
  const matches = String(str ?? '').match(/\{(\w+)\}/g) || [];
  return [...new Set(matches)].sort().join(',');
}

function walkVueFiles(dir, list = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walkVueFiles(full, list);
    else if (full.endsWith('.vue')) list.push(full);
  }
  return list;
}

function checkUsedKeys(zhMap) {
  const errors = [];
  const used = new Set();
  const re = /\bt\(\s*['"]([a-zA-Z0-9_.]+)['"]/g;
  function walkSrc(dir, list = []) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walkSrc(full, list);
      else if (full.endsWith('.vue') || full.endsWith('.ts')) list.push(full);
    }
    return list;
  }
  for (const file of walkSrc(SRC_DIR)) {
    if (file.startsWith(I18N_DIR)) continue;
    const content = fs.readFileSync(file, 'utf8');
    for (const m of content.matchAll(re)) {
      used.add(m[1]);
    }
  }
  const missing = [...used].filter((k) => !(k in zhMap)).sort();
  if (missing.length > 0) {
    errors.push(`[missing-used-key] ${missing.length} keys used in code but missing in zh-CN:\n    ${missing.join('\n    ')}`);
  }
  return errors;
}

function checkLocales() {
  const maps = {};
  for (const loc of LOCALES) {
    maps[loc.code] = flattenDict(loadLocaleDict(loc.file, loc.exportName));
  }
  const baseKeys = Object.keys(maps['zh-CN']).sort();
  const baseSet = new Set(baseKeys);
  const errors = [];

  for (const loc of LOCALES) {
    const dict = maps[loc.code];
    const keys = Object.keys(dict);
    const missing = baseKeys.filter((k) => !(k in dict));
    const extra = keys.filter((k) => !baseSet.has(k));
    const empty = keys.filter((k) => !String(dict[k] ?? '').trim());
    const badPlaceholders = [];

    if (loc.code !== 'zh-CN') {
      for (const k of baseKeys) {
        if (!(k in dict)) continue;
        const basePh = extractPlaceholders(maps['zh-CN'][k]);
        const curPh = extractPlaceholders(dict[k]);
        if (basePh !== curPh) {
          badPlaceholders.push(`${k} (expected [${basePh}] got [${curPh}])`);
        }
      }
      const zhLeak = keys.filter((k) => /[\u4e00-\u9fa5]/.test(String(dict[k] ?? '')));
      if (zhLeak.length) {
        errors.push(`[${loc.code}] contains untranslated Chinese (${zhLeak.length}): ${zhLeak.slice(0, 10).join(', ')}`);
      }
    }

    if (missing.length) {
      errors.push(`[${loc.code}] missing ${missing.length} keys: ${missing.slice(0, 10).join(', ')}${missing.length > 10 ? ' ...' : ''}`);
    }
    if (extra.length) {
      errors.push(`[${loc.code}] extra ${extra.length} keys: ${extra.slice(0, 10).join(', ')}${extra.length > 10 ? ' ...' : ''}`);
    }
    if (empty.length) {
      errors.push(`[${loc.code}] empty values (${empty.length}): ${empty.slice(0, 10).join(', ')}`);
    }
    if (badPlaceholders.length) {
      errors.push(`[${loc.code}] placeholder mismatch (${badPlaceholders.length}): ${badPlaceholders.slice(0, 8).join('; ')}`);
    }

    console.log(
      `[i18n] ${loc.code}: ${keys.length} keys | missing=${missing.length} | extra=${extra.length} | empty=${empty.length} | placeholderMismatch=${badPlaceholders.length}`,
    );
  }

  return { errors, zhMap: maps['zh-CN'] };
}

function checkVueTemplates() {
  const files = walkVueFiles(SRC_DIR);
  const errors = [];
  for (const file of files) {
    const rel = path.relative(ROOT, file).replace(/\\/g, '/');
    const content = fs.readFileSync(file, 'utf8');

    const tplMatch = content.match(/<template[^>]*>([\s\S]*?)<\/template>/);
    if (tplMatch) {
      const tplNoComments = tplMatch[1].replace(/<!--[\s\S]*?-->/g, '');
      const zhHits = tplNoComments.match(/[\u4e00-\u9fa5]+/g);
      if (zhHits && zhHits.length > 0) {
        errors.push(`[template-zh] ${rel}: ${zhHits.length} hardcoded Chinese segment(s), sample: ${zhHits.slice(0, 5).join(', ')}`);
      }
    }

    const isZhHits = content.match(/\bisZh(?:\.value)?\s*\?/g);
    if (isZhHits && isZhHits.length > 0) {
      errors.push(`[isZh-ternary] ${rel}: ${isZhHits.length} occurrence(s) of "isZh ?"`);
    }
  }
  return errors;
}

function checkFormatUtils() {
  const formatFile = path.join(SRC_DIR, 'shared', 'utils', 'format.ts');
  const content = fs.readFileSync(formatFile, 'utf8');
  const noComments = content
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/\/\/[^\r\n]*/g, '');
  const zhHits = noComments.match(/[\u4e00-\u9fa5]+/g);
  if (zhHits && zhHits.length > 0) {
    return [`[format-zh] src/shared/utils/format.ts: ${zhHits.length} hardcoded Chinese segment(s), sample: ${zhHits.slice(0, 5).join(', ')}`];
  }
  return [];
}

try {
  const { errors: localeErrors, zhMap } = checkLocales();
  const templateErrors = checkVueTemplates();
  const usedKeyErrors = checkUsedKeys(zhMap);
  const formatErrors = checkFormatUtils();
  const allErrors = [...localeErrors, ...templateErrors, ...usedKeyErrors, ...formatErrors];
  if (allErrors.length > 0) {
    console.error('\n[check-i18n] FAILED:');
    for (const err of allErrors) {
      console.error(`  - ${err}`);
    }
    process.exit(1);
  }
  console.log('\n[check-i18n] PASS: All 5 locales aligned, 0 empty values, 0 placeholder mismatches, 0 template hardcoded Chinese, 0 isZh ternaries.');
} catch (err) {
  console.error('[check-i18n] ERROR:', err);
  process.exit(1);
}
