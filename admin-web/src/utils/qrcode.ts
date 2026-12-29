/**
 * 轻量级纯内置 QR Code（ISO/IEC 18004）矩阵生成器
 * 支持 UTF-8 Byte 模式、纠错等级 M（15%）、Version 1 ~ 10（最大 213 字节）
 * 零外部依赖，离线可用
 */

// Version 1..10 在纠错等级 M 下的参数：[数据码字总数, 每块数据码字数, 纠错码字每块, 块数(组1), 块数(组2), 组2每块数据码字数]
// 为简化并保证 100% 规范一致，直接按官方标准表定义：
// [totalDataCodewords, ecCodewordsPerBlock, group1Blocks, group1DataCw, group2Blocks, group2DataCw]
const VERSION_EC_M_TABLE: Array<[number, number, number, number, number, number]> = [
  [0, 0, 0, 0, 0, 0], // placeholder index 0
  [16, 10, 1, 16, 0, 0], // V1 (21x21)
  [28, 16, 1, 28, 0, 0], // V2 (25x25)
  [44, 26, 1, 44, 0, 0], // V3 (29x29)
  [64, 18, 2, 32, 0, 0], // V4 (33x33)
  [86, 24, 2, 43, 0, 0], // V5 (37x37)
  [108, 16, 4, 27, 0, 0], // V6 (41x41)
  [124, 18, 4, 31, 0, 0], // V7 (45x45)
  [154, 22, 2, 38, 2, 39], // V8 (49x49)
  [182, 22, 3, 36, 2, 37], // V9 (53x53)
  [216, 26, 4, 43, 1, 44] // V10 (57x57)
]

const ALIGNMENT_PATTERNS: number[][] = [
  [],
  [], // V1
  [6, 18], // V2
  [6, 22], // V3
  [6, 26], // V4
  [6, 30], // V5
  [6, 34], // V6
  [6, 22, 38], // V7
  [6, 24, 42], // V8
  [6, 26, 46], // V9
  [6, 28, 50] // V10
]

// GF(256) 对数表与反对数表（本原多项式 0x11d）
const GF_EXP = new Uint8Array(512)
const GF_LOG = new Uint8Array(256)

;(() => {
  let x = 1
  for (let i = 0; i < 255; i++) {
    GF_EXP[i] = x
    GF_LOG[x] = i
    x <<= 1
    if (x & 0x100) {
      x ^= 0x11d
    }
  }
  for (let i = 255; i < 512; i++) {
    GF_EXP[i] = GF_EXP[i - 255]
  }
})()

function gfMul(a: number, b: number): number {
  if (a === 0 || b === 0) return 0
  return GF_EXP[GF_LOG[a] + GF_LOG[b]]
}

function rsGeneratorPoly(degree: number): Uint8Array {
  let poly = new Uint8Array([1])
  for (let i = 0; i < degree; i++) {
    const next = new Uint8Array(poly.length + 1)
    const factor = GF_EXP[i]
    for (let j = 0; j < poly.length; j++) {
      next[j] ^= poly[j]
      next[j + 1] ^= gfMul(poly[j], factor)
    }
    poly = next
  }
  return poly
}

function rsEncode(data: Uint8Array, ecCount: number): Uint8Array {
  const gen = rsGeneratorPoly(ecCount)
  const res = new Uint8Array(data.length + ecCount)
  res.set(data, 0)
  for (let i = 0; i < data.length; i++) {
    const coef = res[i]
    if (coef !== 0) {
      for (let j = 0; j < gen.length; j++) {
        res[i + j] ^= gfMul(gen[j], coef)
      }
    }
  }
  return res.slice(data.length)
}

function chooseVersion(byteLen: number): number {
  for (let v = 1; v <= 10; v++) {
    const totalDataBytes = VERSION_EC_M_TABLE[v][0]
    // Mode (4 bits) + CharCount (8 bits for V1-9, 16 bits for V10+) + data
    const headerBits = v <= 9 ? 12 : 20
    const availableBytes = Math.floor((totalDataBytes * 8 - headerBits) / 8)
    if (byteLen <= availableBytes) {
      return v
    }
  }
  throw new Error('QRCode 内容过长，超出 Version 10 容量限制')
}

function buildCodewords(bytes: Uint8Array, version: number): Uint8Array {
  const [totalDataCw, ecPerBlock, g1Blocks, g1DataCw, g2Blocks, g2DataCw] =
    VERSION_EC_M_TABLE[version]

  const bits: number[] = []
  const pushBits = (val: number, len: number) => {
    for (let i = len - 1; i >= 0; i--) {
      bits.push((val >>> i) & 1)
    }
  }

  // Byte mode indicator: 0100
  pushBits(0b0100, 4)
  // Character count indicator
  pushBits(bytes.length, version <= 9 ? 8 : 16)
  // Payload bytes
  for (const b of bytes) {
    pushBits(b, 8)
  }
  // Terminator (up to 4 zero bits)
  const totalBits = totalDataCw * 8
  const terminatorLen = Math.min(4, totalBits - bits.length)
  pushBits(0, terminatorLen)

  // Pad to byte boundary
  while (bits.length % 8 !== 0) {
    bits.push(0)
  }

  // Pad codewords 0xEC, 0x11
  const dataCws: number[] = []
  for (let i = 0; i < bits.length; i += 8) {
    let byteVal = 0
    for (let j = 0; j < 8; j++) {
      byteVal = (byteVal << 1) | bits[i + j]
    }
    dataCws.push(byteVal)
  }
  let padToggle = true
  while (dataCws.length < totalDataCw) {
    dataCws.push(padToggle ? 0xec : 0x11)
    padToggle = !padToggle
  }

  // Split into blocks & compute RS EC
  const dataBlocks: Uint8Array[] = []
  const ecBlocks: Uint8Array[] = []
  let offset = 0
  for (let i = 0; i < g1Blocks; i++) {
    const block = new Uint8Array(dataCws.slice(offset, offset + g1DataCw))
    dataBlocks.push(block)
    ecBlocks.push(rsEncode(block, ecPerBlock))
    offset += g1DataCw
  }
  for (let i = 0; i < g2Blocks; i++) {
    const block = new Uint8Array(dataCws.slice(offset, offset + g2DataCw))
    dataBlocks.push(block)
    ecBlocks.push(rsEncode(block, ecPerBlock))
    offset += g2DataCw
  }

  // Interleave data codewords
  const result: number[] = []
  const maxDataLen = Math.max(g1DataCw, g2DataCw)
  for (let i = 0; i < maxDataLen; i++) {
    for (const block of dataBlocks) {
      if (i < block.length) {
        result.push(block[i])
      }
    }
  }
  // Interleave EC codewords
  for (let i = 0; i < ecPerBlock; i++) {
    for (const ec of ecBlocks) {
      result.push(ec[i])
    }
  }

  return new Uint8Array(result)
}

function createMatrix(version: number): {
  size: number
  modules: number[][]
  isFunction: boolean[][]
} {
  const size = version * 4 + 17
  const modules = Array.from({ length: size }, () => Array<number>(size).fill(0))
  const isFunction = Array.from({ length: size }, () => Array<boolean>(size).fill(false))

  const setFunc = (r: number, c: number, val: number) => {
    modules[r][c] = val
    isFunction[r][c] = true
  }

  const placeFinder = (row: number, col: number) => {
    for (let r = -1; r <= 7; r++) {
      for (let c = -1; c <= 7; c++) {
        const rr = row + r
        const cc = col + c
        if (rr < 0 || rr >= size || cc < 0 || cc >= size) continue
        const inOuter = r >= 0 && r <= 6 && c >= 0 && c <= 6
        const onBorder = r === 0 || r === 6 || c === 0 || c === 6
        const inInner = r >= 2 && r <= 4 && c >= 2 && c <= 4
        setFunc(rr, cc, inOuter && (onBorder || inInner) ? 1 : 0)
      }
    }
  }

  placeFinder(0, 0)
  placeFinder(0, size - 7)
  placeFinder(size - 7, 0)

  // Timing patterns
  for (let i = 8; i < size - 8; i++) {
    const val = i % 2 === 0 ? 1 : 0
    setFunc(6, i, val)
    setFunc(i, 6, val)
  }

  // Dark module
  setFunc(size - 8, 8, 1)

  // Alignment patterns
  const alignCoords = ALIGNMENT_PATTERNS[version]
  for (const r of alignCoords) {
    for (const c of alignCoords) {
      if (isFunction[r][c]) continue
      for (let dr = -2; dr <= 2; dr++) {
        for (let dc = -2; dc <= 2; dc++) {
          const isEdge = Math.abs(dr) === 2 || Math.abs(dc) === 2 || (dr === 0 && dc === 0)
          setFunc(r + dr, c + dc, isEdge ? 1 : 0)
        }
      }
    }
  }

  // Reserve format info areas
  for (let i = 0; i <= 8; i++) {
    if (!isFunction[8][i]) isFunction[8][i] = true
    if (!isFunction[i][8]) isFunction[i][8] = true
  }
  for (let i = size - 8; i < size; i++) {
    if (!isFunction[8][i]) isFunction[8][i] = true
    if (!isFunction[i][8]) isFunction[i][8] = true
  }

  // Reserve version info areas for V7+
  if (version >= 7) {
    for (let i = 0; i < 6; i++) {
      for (let j = 0; j < 3; j++) {
        isFunction[i][size - 11 + j] = true
        isFunction[size - 11 + j][i] = true
      }
    }
  }

  return { size, modules, isFunction }
}

function placeDataBits(
  size: number,
  modules: number[][],
  isFunction: boolean[][],
  codewords: Uint8Array
): void {
  const totalBits = codewords.length * 8
  let bitIdx = 0
  let up = true
  for (let col = size - 1; col >= 1; col -= 2) {
    if (col === 6) col-- // Skip vertical timing pattern
    for (let i = 0; i < size; i++) {
      const row = up ? size - 1 - i : i
      for (let dc = 0; dc < 2; dc++) {
        const c = col - dc
        if (!isFunction[row][c]) {
          let bit = 0
          if (bitIdx < totalBits) {
            const byteIdx = bitIdx >>> 3
            const bitOffset = 7 - (bitIdx & 7)
            bit = (codewords[byteIdx] >>> bitOffset) & 1
            bitIdx++
          }
          modules[row][c] = bit
        }
      }
    }
    up = !up
  }
}

function applyMask(
  size: number,
  modules: number[][],
  isFunction: boolean[][],
  maskId: number
): number[][] {
  const masked = modules.map((row) => [...row])
  for (let r = 0; r < size; r++) {
    for (let c = 0; c < size; c++) {
      if (isFunction[r][c]) continue
      let invert = false
      switch (maskId) {
        case 0:
          invert = (r + c) % 2 === 0
          break
        case 1:
          invert = r % 2 === 0
          break
        case 2:
          invert = c % 3 === 0
          break
        case 3:
          invert = (r + c) % 3 === 0
          break
        case 4:
          invert = (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0
          break
        case 5:
          invert = ((r * c) % 2) + ((r * c) % 3) === 0
          break
        case 6:
          invert = (((r * c) % 2) + ((r * c) % 3)) % 2 === 0
          break
        case 7:
          invert = (((r + c) % 2) + ((r * c) % 3)) % 2 === 0
          break
      }
      if (invert) {
        masked[r][c] ^= 1
      }
    }
  }
  return masked
}

function writeFormatAndVersionInfo(
  size: number,
  modules: number[][],
  version: number,
  maskId: number
): void {
  // EC Level M = 00
  const data = (0b00 << 3) | maskId
  let rem = data
  for (let i = 0; i < 10; i++) {
    rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537)
  }
  const formatBits = ((data << 10) | rem) ^ 0x5412

  for (let i = 0; i <= 5; i++) {
    modules[8][i] = (formatBits >>> (14 - i)) & 1
  }
  modules[8][7] = (formatBits >>> 8) & 1
  modules[8][8] = (formatBits >>> 7) & 1
  modules[7][8] = (formatBits >>> 6) & 1
  for (let i = 9; i < 15; i++) {
    modules[14 - i][8] = (formatBits >>> (14 - i)) & 1
  }

  for (let i = 0; i < 8; i++) {
    modules[8][size - 1 - i] = (formatBits >>> i) & 1
  }
  for (let i = 8; i < 15; i++) {
    modules[size - 15 + i][8] = (formatBits >>> i) & 1
  }

  if (version >= 7) {
    let vRem = version
    for (let i = 0; i < 12; i++) {
      vRem = (vRem << 1) ^ (((vRem >>> 11) & 1) * 0x1f25)
    }
    const vBits = (version << 12) | vRem
    for (let i = 0; i < 18; i++) {
      const bit = (vBits >>> i) & 1
      const r = Math.floor(i / 3)
      const c = size - 11 + (i % 3)
      modules[r][c] = bit
      modules[c][r] = bit
    }
  }
}

function evaluatePenalty(size: number, modules: number[][]): number {
  let penalty = 0
  // Rule 1: consecutive modules in row/col
  for (let r = 0; r < size; r++) {
    let runColor = modules[r][0]
    let runLen = 1
    for (let c = 1; c < size; c++) {
      if (modules[r][c] === runColor) {
        runLen++
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5)
        runColor = modules[r][c]
        runLen = 1
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5)
  }
  for (let c = 0; c < size; c++) {
    let runColor = modules[0][c]
    let runLen = 1
    for (let r = 1; r < size; r++) {
      if (modules[r][c] === runColor) {
        runLen++
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5)
        runColor = modules[r][c]
        runLen = 1
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5)
  }
  // Rule 2: 2x2 blocks
  for (let r = 0; r < size - 1; r++) {
    for (let c = 0; c < size - 1; c++) {
      const v = modules[r][c]
      if (v === modules[r][c + 1] && v === modules[r + 1][c] && v === modules[r + 1][c + 1]) {
        penalty += 3
      }
    }
  }
  return penalty
}

/**
 * 生成二维码布尔矩阵（true 为深色模块，false 为浅色模块）
 */
export function generateQrMatrix(text: string): boolean[][] {
  const bytes = new TextEncoder().encode(text)
  const version = chooseVersion(bytes.length)
  const codewords = buildCodewords(bytes, version)
  const { size, modules, isFunction } = createMatrix(version)
  placeDataBits(size, modules, isFunction, codewords)

  let bestMask = 0
  let bestPenalty = Number.POSITIVE_INFINITY
  let bestMatrix = modules

  for (let maskId = 0; maskId < 8; maskId++) {
    const candidate = applyMask(size, modules, isFunction, maskId)
    writeFormatAndVersionInfo(size, candidate, version, maskId)
    const p = evaluatePenalty(size, candidate)
    if (p < bestPenalty) {
      bestPenalty = p
      bestMask = maskId
      bestMatrix = candidate
    }
  }
  void bestMask

  return bestMatrix.map((row) => row.map((v) => v === 1))
}
