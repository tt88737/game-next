const BASE_URL = process.env.STRESS_BASE_URL || 'http://127.0.0.1:8810'
const ADMIN_USER = process.env.STRESS_ADMIN_USER || 'admin'
const ADMIN_PASS = process.env.STRESS_ADMIN_PASS || 'Admin@123'

function percentile(sorted, p) {
  if (!sorted.length) return 0
  const idx = Math.min(sorted.length - 1, Math.max(0, Math.ceil((p / 100) * sorted.length) - 1))
  return Math.round(sorted[idx])
}

async function reqJson(path, { method = 'GET', token = '', body = undefined } = {}) {
  const start = performance.now()
  const headers = { Accept: 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  let payload
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json; charset=utf-8'
    payload = JSON.stringify(body)
  }
  const resp = await fetch(`${BASE_URL}${path}`, { method, headers, body: payload })
  const elapsed = performance.now() - start
  const raw = await resp.text()
  let json = null
  try {
    json = raw ? JSON.parse(raw) : null
  } catch {}
  return { status: resp.status, json, raw, elapsed }
}

const results = []
function record(name, ok, detail) {
  results.push({ name, ok, detail })
  console.log(`[${ok ? 'PASS' : 'FAIL'}] ${name} — ${detail}`)
}

async function run() {
  const ts = Math.floor(Date.now() / 1000)
  const stressAccount = `st_user_${ts}`
  const stressPass = 'Stress@123'

  console.log('=================================================================')
  console.log(` game-next 并发压力与安全边界测试 (BaseUrl=${BASE_URL})`)
  console.log('=================================================================')

  // 1. Read throughput stress: 120 requests across 3 public endpoints (40 rounds × 3)
  const readTargets = [
    '/api/v1/health',
    '/api/v1/h5/public/landing/store-main',
    '/api/v1/h5/ops/banners'
  ]
  const totalReadReqs = 120
  const readLatencies = []
  let readOk = 0
  let read5xx = 0
  const t0 = performance.now()
  const concurrency = 20
  let nextIdx = 0
  async function readWorker() {
    while (true) {
      const i = nextIdx++
      if (i >= totalReadReqs) break
      const path = readTargets[i % readTargets.length]
      try {
        const r = await reqJson(path)
        readLatencies.push(r.elapsed)
        if (r.status >= 500) read5xx++
        if (r.status === 200 && r.json && r.json.code === 0) readOk++
      } catch {
        read5xx++
      }
    }
  }
  await Promise.all(Array.from({ length: concurrency }, () => readWorker()))
  const totalMs = performance.now() - t0
  readLatencies.sort((a, b) => a - b)
  const qps = Math.round((totalReadReqs / (totalMs / 1000)) * 10) / 10
  const p50 = percentile(readLatencies, 50)
  const p95 = percentile(readLatencies, 95)
  const p99 = percentile(readLatencies, 99)
  record(
    '1.1 公开接口并发读压测 (120 reqs / 20 conc)',
    readOk === totalReadReqs && read5xx === 0,
    `ok=${readOk}/${totalReadReqs}, 5xx=${read5xx}, qps=${qps}, P50=${p50}ms, P95=${p95}ms, P99=${p99}ms`
  )

  // Login admin & register stress member
  const admLogin = await reqJson('/api/v1/admin/auth/login', {
    method: 'POST',
    body: { username: ADMIN_USER, password: ADMIN_PASS }
  })
  const admToken = admLogin.json?.data?.token || admLogin.json?.data?.accessToken || ''
  record('0.1 管理员登录', !!admToken, `code=${admLogin.json?.code}`)
  if (!admToken) throw new Error('Admin login failed')

  const stReg = await reqJson('/api/v1/h5/auth/register', {
    method: 'POST',
    body: { account: stressAccount, password: stressPass, nickname: '压测账号', channelCode: 'default' }
  })
  const stToken = stReg.json?.data?.token || ''
  const stUserId = stReg.json?.data?.userId
  record('0.2 注册并发压测专用账号', !!stToken && !!stUserId, `userId=${stUserId}, account=${stressAccount}`)

  try {
    // Recharge 100.00 and approve
    const rc = await reqJson('/api/v1/h5/finance/recharge', {
      method: 'POST',
      token: stToken,
      body: { amount: 100.0, channelCode: 'BANK_TRANSFER', channelName: '银行卡转账', remark: '压测充值' }
    })
    const rcId = rc.json?.data?.id
    const approve = await reqJson(`/api/v1/admin/finance/recharge/${rcId}/approve`, {
      method: 'POST',
      token: admToken,
      body: { remark: '压测审核' }
    })
    const w0 = await reqJson('/api/v1/h5/finance/wallet', { token: stToken })
    const bal0 = Number(w0.json?.data?.balance ?? -1)
    record('0.3 初始化 100.00 可用余额', approve.json?.code === 0 && bal0 === 100, `balance=${bal0}`)

    // 2. Double-spend race: 20 concurrent safe/transfer-in of 100.00
    const raceN = 20
    const raceStart = performance.now()
    const safeRes = await Promise.all(
      Array.from({ length: raceN }, () =>
        reqJson('/api/v1/h5/safe/transfer-in', {
          method: 'POST',
          token: stToken,
          body: { amount: 100.0 }
        })
      )
    )
    const raceMs = Math.round(performance.now() - raceStart)
    const safeSuccess = safeRes.filter((r) => r.status === 200 && r.json?.code === 0).length
    const safe5xx = safeRes.filter((r) => r.status >= 500).length
    const wAfterSafe = await reqJson('/api/v1/h5/finance/wallet', { token: stToken })
    const sInfo = await reqJson('/api/v1/h5/safe/info', { token: stToken })
    const balAfterSafe = Number(wAfterSafe.json?.data?.balance ?? -1)
    const safeBal = Number(sInfo.json?.data?.balance ?? sInfo.json?.data?.safeBalance ?? -1)
    record(
      '2.1 并发双花竞态：20 并发保险箱转入 100.00',
      safeSuccess === 1 && balAfterSafe === 0 && safeBal === 100 && safe5xx === 0,
      `success=${safeSuccess}/${raceN}, 5xx=${safe5xx}, wallet=${balAfterSafe}, safe=${safeBal}, elapsed=${raceMs}ms`
    )

    // Restore 100.00 from safe to wallet
    const back = await reqJson('/api/v1/h5/safe/transfer-out', {
      method: 'POST',
      token: stToken,
      body: { amount: 100.0 }
    })
    record('2.2 保险箱转出恢复 100.00', back.json?.code === 0, `code=${back.json?.code}`)

    // 3. Concurrent lottery bet race: 15 concurrent bets of 100.00
    const meta = await reqJson('/api/v1/h5/game/lottery/meta?gameKind=WIN_GO', { token: stToken })
    const roomCode = meta.json?.data?.rooms?.[0]?.roomCode || '101'
    let issueNo = ''
    for (let i = 0; i < 4; i++) {
      const curr = await reqJson(`/api/v1/h5/game/lottery/current?roomCode=${roomCode}`, { token: stToken })
      if (curr.json?.code === 0 && !curr.json.data.closed && curr.json.data.countdownSeconds > 3) {
        issueNo = curr.json.data.issueNo
        break
      }
      await new Promise((r) => setTimeout(r, 5000))
    }
    const betRaceN = 15
    const betRes = await Promise.all(
      Array.from({ length: betRaceN }, () =>
        reqJson('/api/v1/h5/game/lottery/bet', {
          method: 'POST',
          token: stToken,
          body: { roomCode, issueNo, playCode: 'COLOR', betContent: 'GREEN', betAmount: 100.0 }
        })
      )
    )
    const betSuccess = betRes.filter((r) => r.status === 200 && r.json?.code === 0).length
    const bet5xx = betRes.filter((r) => r.status >= 500).length
    const wAfterBet = await reqJson('/api/v1/h5/finance/wallet', { token: stToken })
    const balAfterBet = Number(wAfterBet.json?.data?.balance ?? -1)
    record(
      '3.1 并发超卖竞态：15 并发彩票下注 100.00',
      betSuccess <= 1 && balAfterBet >= 0 && bet5xx === 0 && (issueNo ? betSuccess === 1 : true),
      `issue=${issueNo}, success=${betSuccess}/${betRaceN}, 5xx=${bet5xx}, finalWallet=${balAfterBet}`
    )

    // 4. Security & Input Boundary Matrix
    const crossAdmin = await reqJson('/api/v1/admin/member/page', { token: stToken })
    record('4.1 越权防护：H5 Token 访问 B 端接口被作用域隔离拦截 (401/403)', [401, 403].includes(crossAdmin.status), `http=${crossAdmin.status}`)

    const crossH5 = await reqJson('/api/v1/h5/finance/wallet', { token: admToken })
    record('4.2 越权防护：Admin Token 访问 C 端接口被作用域隔离拦截 (401/403)', [401, 403].includes(crossH5.status), `http=${crossH5.status}`)

    const unauthAdmin = await reqJson('/api/v1/admin/member/page')
    const unauthH5 = await reqJson('/api/v1/h5/finance/wallet')
    record('4.3 未登录访问私有接口返回 401', unauthAdmin.status === 401 && unauthH5.status === 401, `admin=${unauthAdmin.status}, h5=${unauthH5.status}`)

    const negRecharge = await reqJson('/api/v1/h5/finance/recharge', {
      method: 'POST',
      token: stToken,
      body: { amount: -50, channelCode: 'BANK_TRANSFER' }
    })
    const zeroSafe = await reqJson('/api/v1/h5/safe/transfer-in', {
      method: 'POST',
      token: stToken,
      body: { amount: 0 }
    })
    const negBet = await reqJson('/api/v1/h5/game/lottery/bet', {
      method: 'POST',
      token: stToken,
      body: { roomCode, issueNo: issueNo || '202612291010001', playCode: 'COLOR', betContent: 'GREEN', betAmount: -10 }
    })
    const boundOk =
      negRecharge.json?.code !== 0 &&
      zeroSafe.json?.code !== 0 &&
      negBet.json?.code !== 0 &&
      negRecharge.status < 500 &&
      zeroSafe.status < 500 &&
      negBet.status < 500
    record(
      '4.4 金额边界防护：负数/零金额充值、保险箱、下注全拦截',
      boundOk,
      `negRc=${negRecharge.status}/${negRecharge.json?.code}, zeroSafe=${zeroSafe.status}/${zeroSafe.json?.code}, negBet=${negBet.status}/${negBet.json?.code}`
    )

    const sqliLogin = await reqJson('/api/v1/h5/auth/login', {
      method: 'POST',
      body: { account: "' OR '1'='1", password: "' OR '1'='1" }
    })
    const sqliSearch = await reqJson(`/api/v1/admin/member/page?account=${encodeURIComponent("' OR '1'='1")}`, {
      token: admToken
    })
    const sqliOk =
      sqliLogin.status < 500 &&
      sqliLogin.json?.code !== 0 &&
      sqliSearch.status === 200 &&
      sqliSearch.json?.code === 0 &&
      (sqliSearch.json?.data?.records?.length ?? 0) === 0
    record(
      '4.5 SQL 注入防护：登录与列表搜索安全处理',
      sqliOk,
      `login=${sqliLogin.status}/${sqliLogin.json?.code}, searchTotal=${sqliSearch.json?.data?.total}`
    )
  } finally {
    if (stUserId) {
      await reqJson(`/api/v1/admin/member/users/${stUserId}/test-flag`, {
        method: 'POST',
        token: admToken,
        body: { isTest: 1 }
      }).catch(() => {})
    }
  }

  const pass = results.filter((r) => r.ok).length
  const fail = results.length - pass
  console.log('\n=================================================================')
  console.log(` 压测与边界汇总: PASS=${pass} | FAIL=${fail} | TOTAL=${results.length}`)
  console.log('=================================================================')
  if (fail > 0) process.exit(1)
}

run().catch((err) => {
  console.error('STRESS_ERROR:', err)
  process.exit(1)
})
