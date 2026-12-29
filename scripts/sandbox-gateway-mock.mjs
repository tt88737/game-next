import http from 'node:http'
import crypto from 'node:crypto'

const PORT = Number(process.env.SANDBOX_PORT || 18999)
const HOST = process.env.SANDBOX_HOST || '127.0.0.1'

const config = {
  paySecret: process.env.SANDBOX_PAY_SECRET || 'sandbox_pay_secret_2026',
  jiliAgentId: process.env.SANDBOX_JILI_AGENT_ID || 'JILI_SANDBOX_AG',
  jiliAgentKey: process.env.SANDBOX_JILI_AGENT_KEY || 'jili_sandbox_key_2026',
  jiliTestAccount: process.env.SANDBOX_JILI_TEST_ACCOUNT || 'sb1',
  jiliWagerId: process.env.SANDBOX_JILI_WAGER_ID || '900001001',
  bukaApiKey: process.env.SANDBOX_BUKA_API_KEY || 'buka_sandbox_key',
  bukaApiSecret: process.env.SANDBOX_BUKA_API_SECRET || 'buka_sandbox_secret',
  aliyunSecret: process.env.SANDBOX_ALIYUN_SECRET || 'aliyun_sandbox_secret'
}

const stats = {
  payIn: { verified: 0, sigFail: 0 },
  payOut: { verified: 0, sigFail: 0 },
  jili: { verified: 0, sigFail: 0, calls: {} },
  bukaSms: { verified: 0, sigFail: 0 },
  aliyunDm: { verified: 0, sigFail: 0 },
  lastErrors: []
}

function recordError(proto, reason) {
  stats.lastErrors.push({ time: new Date().toISOString(), proto, reason })
  if (stats.lastErrors.length > 20) stats.lastErrors.shift()
}

function md5Hex(input) {
  return crypto.createHash('md5').update(input, 'utf8').digest('hex').toLowerCase()
}

function buildAsciiSignString(params, excludeSet) {
  return Object.keys(params)
    .filter((k) => !excludeSet.has(k) && params[k] !== null && params[k] !== undefined && String(params[k]).trim() !== '')
    .sort()
    .map((k) => `${k}=${String(params[k]).trim()}`)
    .join('&')
}

function percentEncode(value) {
  return encodeURIComponent(String(value))
    .replace(/\+/g, '%20')
    .replace(/\*/g, '%2A')
    .replace(/%7E/g, '~')
    .replace(/!/g, '%21')
    .replace(/'/g, '%27')
    .replace(/\(/g, '%28')
    .replace(/\)/g, '%29')
}

function parseFormOrdered(raw) {
  const entries = []
  if (!raw || !raw.trim()) return entries
  for (const pair of raw.split('&')) {
    if (!pair) continue
    const idx = pair.indexOf('=')
    if (idx < 0) {
      entries.push([decodeURIComponent(pair.replace(/\+/g, ' ')), ''])
    } else {
      const k = decodeURIComponent(pair.slice(0, idx).replace(/\+/g, ' '))
      const v = decodeURIComponent(pair.slice(idx + 1).replace(/\+/g, ' '))
      entries.push([k, v])
    }
  }
  return entries
}

function entriesToObj(entries) {
  const obj = {}
  for (const [k, v] of entries) obj[k] = v
  return obj
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = []
    req.on('data', (c) => chunks.push(c))
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')))
    req.on('error', reject)
  })
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data)
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' })
  res.end(body)
}

function formatJiliDateUtcMinus4(date) {
  const d = new Date(date.getTime() - 4 * 3600 * 1000)
  const yy = String(d.getUTCFullYear()).slice(-2)
  const mm = String(d.getUTCMonth() + 1).padStart(2, '0')
  const day = String(d.getUTCDate()) // matches Java DateTimeFormatter "yyMMd" (no leading zero on single-digit day)
  return `${yy}${mm}${day}`
}

function verifyJiliKey(entries) {
  const map = entriesToObj(entries)
  const incomingKey = map.Key || ''
  const agentId = map.AgentId || ''
  if (!incomingKey || !agentId || agentId !== config.jiliAgentId) {
    return { ok: false, reason: `AgentId mismatch or missing Key (got=${agentId})` }
  }
  const withoutAuth = entries
    .filter(([k]) => k !== 'Key' && k !== 'AgentId')
    .map(([k, v]) => `${k}=${v}`)
    .join('&')
  const raw = withoutAuth ? `${withoutAuth}&AgentId=${agentId}` : `AgentId=${agentId}`

  // Accept current UTC-4 date (and ±1 hour boundary tolerance around midnight)
  const now = new Date()
  for (const deltaMs of [0, -3600 * 1000, 3600 * 1000]) {
    const datePart = formatJiliDateUtcMinus4(new Date(now.getTime() + deltaMs))
    const keyG = md5Hex(datePart + agentId + config.jiliAgentKey)
    const expectedCore = md5Hex(raw + keyG)
    if (incomingKey.length === expectedCore.length + 12 && incomingKey.slice(6, -6).toLowerCase() === expectedCore) {
      return { ok: true, map }
    }
  }
  return { ok: false, reason: `JILI Key mismatch for raw="${raw}"` }
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${HOST}:${PORT}`)
  const pathname = url.pathname
  const method = (req.method || 'GET').toUpperCase()
  const rawBody = await readBody(req)

  try {
    // 0. Sandbox stats / config
    if (method === 'GET' && pathname === '/sandbox/stats') {
      return sendJson(res, 200, { ok: true, config: { jiliTestAccount: config.jiliTestAccount, jiliWagerId: config.jiliWagerId }, stats })
    }
    if (method === 'POST' && pathname === '/sandbox/config') {
      const body = rawBody ? JSON.parse(rawBody) : {}
      for (const k of Object.keys(config)) {
        if (body[k] !== undefined && body[k] !== null && body[k] !== '') {
          config[k] = String(body[k])
        }
      }
      if (body.resetStats) {
        stats.payIn = { verified: 0, sigFail: 0 }
        stats.payOut = { verified: 0, sigFail: 0 }
        stats.jili = { verified: 0, sigFail: 0, calls: {} }
        stats.bukaSms = { verified: 0, sigFail: 0 }
        stats.aliyunDm = { verified: 0, sigFail: 0 }
        stats.lastErrors = []
      }
      return sendJson(res, 200, { ok: true, jiliTestAccount: config.jiliTestAccount, jiliWagerId: config.jiliWagerId })
    }

    // 1. AG_PAY: /pay/ag/api/payIn & /pay/ag/api/payOut
    if (method === 'POST' && (pathname === '/pay/ag/api/payIn' || pathname === '/pay/ag/api/payOut')) {
      const isPayIn = pathname.endsWith('/payIn')
      const bucket = isPayIn ? stats.payIn : stats.payOut
      const params = rawBody ? JSON.parse(rawBody) : {}
      const incomingSign = String(params.sign || '').toLowerCase()
      const canonical = buildAsciiSignString(params, new Set(['sign']))
      const expected = md5Hex(`${canonical}&key=${config.paySecret}`)
      if (!incomingSign || incomingSign !== expected) {
        bucket.sigFail++
        recordError(isPayIn ? 'AG_PAY_IN' : 'AG_PAY_OUT', `expected=${expected} got=${incomingSign} canonical=${canonical}`)
        return sendJson(res, 401, { code: 401, msg: 'invalid_sign' })
      }
      bucket.verified++
      const orderNo = String(params.orderNo || 'UNKNOWN')
      if (isPayIn) {
        return sendJson(res, 200, {
          code: 0,
          msg: 'success',
          orderNo: `AG_EXT_${orderNo}`,
          payUrl: `http://${HOST}:${PORT}/cashier/${encodeURIComponent(orderNo)}`
        })
      }
      return sendJson(res, 200, {
        code: 0,
        msg: 'success',
        orderNo: `AG_WDR_${orderNo}`
      })
    }

    // 2. JILI Transfer API: /game/jili/*
    if (method === 'POST' && pathname.startsWith('/game/jili/')) {
      const action = pathname.slice('/game/jili/'.length)
      const entries = parseFormOrdered(rawBody)
      const check = verifyJiliKey(entries)
      if (!check.ok) {
        stats.jili.sigFail++
        recordError(`JILI_${action}`, check.reason)
        return sendJson(res, 401, { ErrorCode: 101, Message: check.reason })
      }
      stats.jili.verified++
      stats.jili.calls[action] = (stats.jili.calls[action] || 0) + 1
      const params = check.map

      switch (action) {
        case 'CreateMember':
          return sendJson(res, 200, { ErrorCode: 0, Message: '', Data: null })
        case 'GetMemberInfo':
          return sendJson(res, 200, {
            ErrorCode: 0,
            Message: '',
            Data: [{ Account: params.Accounts || config.jiliTestAccount, Balance: 88.5, Status: 1 }]
          })
        case 'ExchangeTransferByAgentId':
          return sendJson(res, 200, {
            ErrorCode: 0,
            Message: '',
            Data: { TransactionId: params.TransactionId || 'TX0', Status: 1 }
          })
        case 'CheckTransferByTransactionId':
          return sendJson(res, 200, { ErrorCode: 0, Message: '', Data: { TransactionId: params.TransactionId || 'TX0', Status: 1 } })
        case 'LoginWithoutRedirect':
          return sendJson(res, 200, {
            ErrorCode: 0,
            Message: '',
            Data: `http://${HOST}:${PORT}/play/jili/${encodeURIComponent(params.GameId || '1')}`
          })
        case 'GetGameList':
          return sendJson(res, 200, {
            ErrorCode: 0,
            Message: '',
            Data: [
              { GameId: 9901, GameCategoryId: 1, name: { 'en-US': 'Sandbox Fortune Gems', 'zh-CN': '沙箱宝石财富' } },
              { GameId: 9902, GameCategoryId: 5, name: { 'en-US': 'Sandbox Mega Fishing', 'zh-CN': '沙箱超级捕鱼' } }
            ]
          })
        case 'GetBetRecordByTime': {
          const nowIso = new Date().toISOString().slice(0, 19)
          return sendJson(res, 200, {
            ErrorCode: 0,
            Message: '',
            Data: {
              Result: [
                {
                  Account: config.jiliTestAccount,
                  WagersId: config.jiliWagerId,
                  GameId: 9901,
                  BetAmount: 20.0,
                  PayoffAmount: 45.0,
                  WagersTime: nowIso,
                  SettlementTime: nowIso
                }
              ],
              Pagination: { CurrentPage: 1, TotalPages: 1, PageLimit: 10000, TotalNumber: 1 }
            }
          })
        }
        default:
          return sendJson(res, 404, { ErrorCode: 404, Message: `Unknown JILI action: ${action}` })
      }
    }

    // 3. BuKa SMS: /sms/buka/v3/sendSms
    if (method === 'POST' && pathname === '/sms/buka/v3/sendSms') {
      const apiKey = String(req.headers['api-key'] || '')
      const ts = String(req.headers['timestamp'] || '')
      const sign = String(req.headers['sign'] || '').toLowerCase()
      const expected = md5Hex(apiKey + config.bukaApiSecret + ts)
      if (!apiKey || apiKey !== config.bukaApiKey || !ts || sign !== expected) {
        stats.bukaSms.sigFail++
        recordError('BUKA_SMS', `apiKey=${apiKey} ts=${ts} expected=${expected} got=${sign}`)
        return sendJson(res, 401, { status: '-1', reason: 'invalid_sign' })
      }
      stats.bukaSms.verified++
      const body = rawBody ? JSON.parse(rawBody) : {}
      return sendJson(res, 200, {
        status: '0',
        reason: 'success',
        array: [{ msgId: `BK-SB-${Date.now()}`, number: body.numbers || '' }]
      })
    }

    // 4. Aliyun DirectMail: /email/aliyun-dm
    if (method === 'POST' && pathname === '/email/aliyun-dm') {
      const entries = parseFormOrdered(rawBody)
      const params = entriesToObj(entries)
      const incomingSign = String(params.Signature || '')
      const sortedKeys = Object.keys(params).filter((k) => k !== 'Signature').sort()
      const canonical = sortedKeys.map((k) => `${percentEncode(k)}=${percentEncode(params[k])}`).join('&')
      const stringToSign = `POST&%2F&${percentEncode(canonical)}`
      const expected = crypto.createHmac('sha1', `${config.aliyunSecret}&`).update(stringToSign, 'utf8').digest('base64')
      if (!incomingSign || incomingSign !== expected) {
        stats.aliyunDm.sigFail++
        recordError('ALIYUN_DM', `expected=${expected} got=${incomingSign}`)
        return sendJson(res, 401, { Code: 'SignatureDoesNotMatch', Message: 'invalid signature' })
      }
      stats.aliyunDm.verified++
      return sendJson(res, 200, { RequestId: `ALIDM-SB-${Date.now()}`, EnvId: 'env-sandbox-1' })
    }

    return sendJson(res, 404, { error: `Not found: ${method} ${pathname}` })
  } catch (err) {
    recordError('SERVER', err && err.message ? err.message : String(err))
    return sendJson(res, 500, { error: err && err.message ? err.message : String(err) })
  }
})

server.listen(PORT, HOST, () => {
  console.log(`[sandbox-gateway-mock] listening on http://${HOST}:${PORT}`)
})
