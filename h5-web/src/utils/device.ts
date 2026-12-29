const DEVICE_FP_STORAGE_KEY = 'h5_device_fp';

let cachedFingerprint: string | null = null;

/**
 * 轻量级纯 JS 同步 SHA-256，返回 64 位十六进制摘要，用于生成稳定的设备指纹
 */
function sha256Hex(input: string): string {
  const utf8 = unescape(encodeURIComponent(input));
  const words: number[] = [];
  for (let i = 0; i < utf8.length; i += 1) {
    words[i >> 2] |= utf8.charCodeAt(i) << (24 - (i % 4) * 8);
  }
  const bitLen = utf8.length * 8;
  words[bitLen >> 5] |= 0x80 << (24 - (bitLen % 32));
  words[(((bitLen + 64) >> 9) << 4) + 15] = bitLen;

  const k = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
  ];

  const h = [
    0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
    0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
  ];

  const rotr = (n: number, x: number): number => (x >>> n) | (x << (32 - n));

  const w = new Array<number>(64);
  for (let i = 0; i < words.length; i += 16) {
    let [a, b, c, d, e, f, g, hh] = h;
    for (let j = 0; j < 64; j += 1) {
      if (j < 16) {
        w[j] = words[i + j] | 0;
      } else {
        const s0 = rotr(7, w[j - 15]) ^ rotr(18, w[j - 15]) ^ (w[j - 15] >>> 3);
        const s1 = rotr(17, w[j - 2]) ^ rotr(19, w[j - 2]) ^ (w[j - 2] >>> 10);
        w[j] = (w[j - 16] + s0 + w[j - 7] + s1) | 0;
      }
      const ch = (e & f) ^ (~e & g);
      const temp1 = (hh + (rotr(6, e) ^ rotr(11, e) ^ rotr(25, e)) + ch + k[j] + w[j]) | 0;
      const maj = (a & b) ^ (a & c) ^ (b & c);
      const temp2 = ((rotr(2, a) ^ rotr(13, a) ^ rotr(22, a)) + maj) | 0;
      hh = g;
      g = f;
      f = e;
      e = (d + temp1) | 0;
      d = c;
      c = b;
      b = a;
      a = (temp1 + temp2) | 0;
    }
    h[0] = (h[0] + a) | 0;
    h[1] = (h[1] + b) | 0;
    h[2] = (h[2] + c) | 0;
    h[3] = (h[3] + d) | 0;
    h[4] = (h[4] + e) | 0;
    h[5] = (h[5] + f) | 0;
    h[6] = (h[6] + g) | 0;
    h[7] = (h[7] + hh) | 0;
  }

  return h.map((val) => (val >>> 0).toString(16).padStart(8, '0')).join('');
}

function getCanvasFingerprint(): string {
  try {
    if (typeof document === 'undefined') return 'no-dom';
    const canvas = document.createElement('canvas');
    canvas.width = 220;
    canvas.height = 48;
    const ctx = canvas.getContext('2d');
    if (!ctx) return 'no-2d';

    ctx.textBaseline = 'top';
    ctx.font = '14px Arial, sans-serif';
    ctx.fillStyle = '#f60';
    ctx.fillRect(10, 4, 80, 20);
    ctx.fillStyle = '#069';
    ctx.fillText('game-next-fp-v1', 14, 8);
    ctx.fillStyle = 'rgba(102, 204, 0, 0.7)';
    ctx.fillText('game-next-fp-v1', 16, 10);

    return canvas.toDataURL();
  } catch {
    return 'canvas-err';
  }
}

function collectDeviceEntropy(): string {
  const ua = typeof navigator !== 'undefined' ? navigator.userAgent || '' : '';
  const lang = typeof navigator !== 'undefined' ? navigator.language || '' : '';
  const screenInfo =
    typeof screen !== 'undefined'
      ? `${screen.width}x${screen.height}x${screen.colorDepth}`
      : '0x0x0';
  const dpr = typeof window !== 'undefined' ? String(window.devicePixelRatio || 1) : '1';
  const canvasFp = getCanvasFingerprint();

  return [ua, lang, screenInfo, dpr, canvasFp].join('|');
}

/**
 * 获取稳定设备指纹（基于 UA、屏幕参数与 Canvas 指纹生成 SHA-256 摘要，并持久化至 localStorage）
 */
export function getDeviceFingerprint(): string {
  if (cachedFingerprint) {
    return cachedFingerprint;
  }

  try {
    if (typeof localStorage !== 'undefined') {
      const stored = localStorage.getItem(DEVICE_FP_STORAGE_KEY);
      if (stored && stored.length >= 16) {
        cachedFingerprint = stored;
        return stored;
      }
    }
  } catch {
    // 隐私模式可能禁止访问 localStorage
  }

  const fp = sha256Hex(collectDeviceEntropy()).slice(0, 32);
  cachedFingerprint = fp;

  try {
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(DEVICE_FP_STORAGE_KEY, fp);
    }
  } catch {
    // 忽略存储写入失败
  }

  return fp;
}
