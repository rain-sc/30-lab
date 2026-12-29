# 後台管理（設計）

階段 3。後端由用戶自己寫（我給規格和提示），前端由前端 session 做 `/admin` 畫面。這份記錄已經決定的設計；API 的細節以 `docs/api/openapi.json` 和 `docs/api-changelog.md` 為準。

## 已決定

| 項目 | 決定 |
|---|---|
| 管理員帳號 | **獨立的 `admins` 集合**，跟玩家完全分開（不在 `users` 加角色） |
| 角色 | 三級：`VIEWER` < `OPERATOR` < `SUPER_ADMIN` |
| 登入 | `/api/admin/auth/*`；cookie `tl_admin_token`（`HttpOnly`、`Path=/api/admin`）；JWT 帶 `type: admin` + `role`，玩家的 token 不能用；Redis `admin-session:{adminId}`，後登入的踢掉前一個、停用時立刻失效 |
| Security | 第二條 `SecurityFilterChain`，只管 `/api/admin/**` |
| 第一個管理員 | 啟動時 `admins` 是空的、且設了 `ADMIN_BOOTSTRAP_USERNAME` / `ADMIN_BOOTSTRAP_PASSWORD`（至少 12 個字元），就建立一個 `SUPER_ADMIN`；已經有管理員就不做 |
| 審計 | `audit_logs` 只新增、不修改不刪除；用自訂註解 + AOP 記錄後台的寫入操作和登入 |
| i18n | 後台畫面做 i18n（前端）；後端只回代碼（錯誤碼、角色、審計動作的 enum），不回給人看的文字 |
| 不做 | 手動指定開獎號碼、直接修改已結算的注單或流水（用補償的 `ADJUSTMENT` 流水 + 審計）、刪除玩家（用停用） |

## 後台前端

**獨立的 Vue 專案**，不放在遊戲端的 Next.js 裡（原本規劃的 `frontend/src/app/admin/` 取消）。

| 項目 | 決定 |
|---|---|
| 技術 | **Vite + Vue 3 + TypeScript + Element Plus + vue-i18n + Pinia + Vue Router + axios** |
| 位置 | monorepo 根目錄的 `admin/`（跟 `frontend/`、`backend/` 同一層） |
| 本機 | http://localhost:3200（`strictPort`，避開遊戲端的 3100） |
| i18n | zh-TW、en；Element Plus 元件的語系跟著切換（`el-config-provider`） |
| 型別 | 跟遊戲端一樣從 `docs/api/openapi.json` 用 openapi-typescript 產生（`npm run gen:api`），只會用到 `/api/admin/**` |
| 圖表 | Recharts 是 React 專用，Vue 用 ECharts（`vue-echarts`）之類的 |
| 開發的 Claude session | 建議另開一個在 `admin/` 啟動的 session，並有自己的 `admin/CLAUDE.md`（跟 `frontend/`、`backend/` 一樣讀根目錄 + 子目錄的 `CLAUDE.md`） |

### 怎麼連後端（重要）

管理員的登入是 **HttpOnly cookie `tl_admin_token`**（`Path=/api/admin`、`SameSite=Lax`），JS 讀不到 token，瀏覽器會自動帶。**前提是 API 請求跟頁面是同一個來源**，所以：

| 環境 | 做法 |
|---|---|
| 本機 | Vite 的 `server.proxy` 把 `/api` 轉到 `http://localhost:8088`；axios 的 `baseURL` 用相對路徑 `/api`。瀏覽器只跟 `localhost:3200` 說話，cookie 正常、不需要 CORS |
| 上線 | 跟遊戲端一樣放 Vercel（另一個 Vercel 專案，Root Directory `admin`），`vercel.json` 用 rewrites 把 `/api/:path*` 轉到 Render 的後端；另外加一條 SPA fallback（其他路徑都回 `index.html`） |

**不要讓瀏覽器直接打 `https://…onrender.com`**：那是跨站請求，`SameSite=Lax` 的 cookie 不會被帶上，登入後每個請求都會是 401；改成跨站 cookie（`SameSite=None`）又要處理 CSRF。用 proxy / rewrites 最簡單。

### 前端要處理的

- 啟動時打 `GET /api/admin/auth/me`：成功就知道是誰、什麼角色（存在 Pinia）；`401` 就導去登入頁
- 任何請求收到 `40100`（沒登入 / 過期）、`40102`（被別處登入踢掉）→ 清掉 Pinia 的登入狀態、導去登入頁
- 選單和路由依角色顯示 / 擋住（只是體驗，**真正的權限檢查在後端**，`VIEWER` 打 `SUPER_ADMIN` 的 API 會收到 `40300`）
- 錯誤依 `code` 翻譯；`40001` 的 `[{ field, rule }]` 對應到 Element Plus 表單欄位的錯誤
- 時間是 UTC ISO 字串，顯示時轉成本地時區；分頁的 `page` 從 1 開始，可以直接對 `el-pagination` 的 `current-page`
- 角色、審計動作、期數狀態都是 enum 代碼，翻譯放在 i18n

## 權限

| 角色 | 儀表板、期數監控 | 玩家管理、注單查詢（階段 C） | 管理員帳號、審計日誌 |
|---|---|---|---|
| `VIEWER` | ✅ | | |
| `OPERATOR` | ✅ | ✅ | |
| `SUPER_ADMIN` | ✅ | ✅ | ✅ |

## 階段

| 階段 | 內容 | 狀態 |
|---|---|---|
| A | 管理員登入與權限、管理員帳號管理、審計日誌 | ✅ 完成 |
| B | 儀表板、期數監控（唯讀） | ✅ 完成 |
| C | 玩家管理（搜尋、詳情、停用 + 踢下線、手動調整積分）、注單查詢 | ✅ 完成 |
| D | 遊戲設定（從資料庫讀、下一期生效）、公告 / 維護模式 | ✅ 完成 |
| E | 報表、CSV 匯出 | ✅ 完成 |

## 階段 A + B 的 API（規劃）

| 方法 | 路徑 | 角色 | 審計 |
|---|---|---|---|
| POST | `/api/admin/auth/login` | 不用登入 | ✅ 成功、失敗 |
| POST | `/api/admin/auth/logout` | 任何 | |
| GET | `/api/admin/auth/me` | 任何 | |
| GET | `/api/admin/admins` | SUPER_ADMIN | |
| POST | `/api/admin/admins` | SUPER_ADMIN | ✅ |
| PATCH | `/api/admin/admins/{id}` | SUPER_ADMIN | ✅ |
| GET | `/api/admin/audit-logs` | SUPER_ADMIN | |
| GET | `/api/admin/dashboard/summary?from&to` | 任何 | |
| GET | `/api/admin/dashboard/trend?days=14` | 任何 | |
| GET | `/api/admin/draws?status&page&size` | 任何 | |
| GET | `/api/admin/draws/{drawNo}` | 任何 | |

## A2 管理員登入的契約（已完成）

後端已完成並匯出 OpenAPI，型別以 `openapi.json` 為準（`npm run gen:api`）。

| 方法 | 路徑 | Body | 成功的 `data` | 可能的錯誤碼 |
|---|---|---|---|---|
| POST | `/api/admin/auth/login` | `{ username, password }` | `AdminResponse`，同時 `Set-Cookie` | `40001`、`40101` 帳號或密碼錯誤、`40103` 帳號已停用 |
| POST | `/api/admin/auth/logout` | 無 | `null`（沒登入也回成功），清掉 cookie | |
| GET | `/api/admin/auth/me` | 無 | `AdminResponse` | `40100` 沒登入 / 過期、`40102` 被別處登入踢掉 |

```ts
// AdminResponse
{
  id: string
  username: string        // 小寫
  displayName: string
  role: 'VIEWER' | 'OPERATOR' | 'SUPER_ADMIN'
  enabled: boolean             // A3 加入
  lastLoginAt: string | null   // UTC ISO；login 回傳的是這次登入的時間；從沒登入過是 null
  createdAt: string            // A3 加入
}
```

- Cookie：`tl_admin_token`，`HttpOnly`、`SameSite=Lax`、`Path=/api/admin`、有效 **8 小時**（不會自動延長，過期就重新登入）
- `username` 不分大小寫（後端轉小寫再查）；`password` 只檢查不是空的，長度規則留給建立管理員的 API（A3）
- `40101` 不區分「沒有這個帳號」和「密碼錯」；`40103` 只在密碼正確時才會出現
- 玩家的 `tl_token` 打 `/api/admin/**` 一律是 `40100`；管理員的 token 也不能打玩家的 API
- 同一個管理員後登入的踢掉前一個（舊的下次請求 `40102`）；後台不做 WebSocket 通知，等下次請求才知道

## A3 角色權限與管理員帳號（已完成）

全部只有 `SUPER_ADMIN` 能用，其他角色是 `40300`。

| 方法 | 路徑 | Body / Query | 成功的 `data` | 可能的錯誤碼 |
|---|---|---|---|---|
| GET | `/api/admin/admins` | `?page=1&size=20`（`size` 最多 100） | `PageResult<AdminResponse>`，依建立時間由舊到新 | |
| POST | `/api/admin/admins` | `{ username, displayName, password, role }` | `AdminResponse`（建立後是啟用的） | `40001`、`40000`（`role` 不是已知的值）、`40901` 帳號已被使用 |
| PATCH | `/api/admin/admins/{id}` | `{ displayName?, role?, enabled?, password? }`，只改有帶的 | `AdminResponse` | `40001`、`40400`、`40905` 不能修改自己的角色、狀態或密碼 |

- 欄位規則：`username` 4–20 個英數字或底線（存成小寫）；`displayName` 去掉頭尾空白後 1–20 個字；`password` 12–64 個字元
- **改角色、停用、重設密碼 → 對方立刻登出**（Redis session 刪掉，對方下次請求 `40100`）。改名稱不影響登入
- **不能改自己的角色、停用自己、用這裡改自己的密碼**（`40905`）：操作的人自己永遠是啟用中的 `SUPER_ADMIN`，系統不會變成一個超級管理員都沒有。值沒變的欄位不算（編輯表單把原本的角色、狀態一起送來沒關係）
- 後端權限：`@EnableMethodSecurity` + `@PreAuthorize("hasRole('SUPER_ADMIN')")`；角色有上下級（`SUPER_ADMIN > OPERATOR > VIEWER`），之後寫 `hasRole('OPERATOR')` 也會放行 `SUPER_ADMIN`
- 自己改密碼（要輸入舊密碼）還沒做，之後需要再加 `/api/admin/auth/password`

## A4 審計日誌（已完成）

| 方法 | 路徑 | Query（都可以不帶） | 成功的 `data` |
|---|---|---|---|
| GET | `/api/admin/audit-logs` | `action`、`actorId`、`success`、`from`（含）、`to`（不含）、`page`、`size` | `PageResult<AuditLogResponse>`，由新到舊 |

只有 `SUPER_ADMIN`；`action` 不是已知的值、`from` / `to` 不是 ISO 時間 → `40001`（`rule = typeMismatch`）。

```ts
// AuditLogResponse
{
  id: string
  at: string                    // UTC ISO
  action: 'ADMIN_LOGIN' | 'ADMIN_CREATE' | 'ADMIN_UPDATE'
  success: boolean
  errorCode: number | null      // 失敗時的錯誤碼
  actorId: string | null        // 登入失敗時是 null
  actorUsername: string | null  // 當時的帳號快照；登入失敗時是輸入的帳號
  targetId: string | null       // 被操作的管理員 id
  detail: Record<string, unknown> | null
  ip: string | null
  userAgent: string | null      // 最多 200 字
}
```

| 動作 | 什麼時候記 | `detail` |
|---|---|---|
| `ADMIN_LOGIN` | 登入，成功、失敗都記（失敗的 `errorCode` 是 `40101` / `40103`） | 無 |
| `ADMIN_CREATE` | 建立管理員 | `{ username, displayName, role }` |
| `ADMIN_UPDATE` | 修改管理員 | 要求修改的欄位：`displayName`、`role`、`enabled`；重設密碼只記 `passwordReset: true` |

- 寫入、權限檢查失敗（`40300`）、業務錯誤都會記成 `success: false`；**欄位驗證失敗（`40001`）不記**，那種請求在進到方法前就被擋下，什麼都沒做
- 紀錄**只新增**：後端沒有任何修改、刪除的 API 或程式路徑（`AuditLogService` 只用 `MongoTemplate` 的 insert / find）
- 後端寫法：在 Controller 方法加 `@Audited(action = …, target = "SpEL", detail = "SpEL")`，`AuditAspect`（`@Aspect` + `@Around`）在呼叫後寫紀錄；SpEL 可以用方法參數（`#id`、`#req`）和回應的 `#data`。之後的後台寫入 API（階段 C、D）照樣加註解就好，要記錄的動作加進 `AuditAction`
- 上線時 IP 靠 `server.forward-headers-strategy=native`（cloud profile）從 Render proxy 的 `X-Forwarded-For` 取得

## 階段 B 儀表板與期數監控（已完成）

任何角色都能用（`@PreAuthorize("hasRole('VIEWER')")`，靠角色上下級放行 `OPERATOR`、`SUPER_ADMIN`），全部唯讀。

| 方法 | 路徑 | Query | 成功的 `data` | 錯誤 |
|---|---|---|---|---|
| GET | `/api/admin/dashboard/summary` | `from`（含）、`to`（不含），**必填**，UTC ISO | `DashboardSummaryResponse` | `from` 不早於 `to`、區間超過 366 天、缺參數 → `40000`；時間格式錯 → `40001` |
| GET | `/api/admin/dashboard/trend` | `days`（預設 14，夾在 1～90）、`tz`（IANA 時區，預設 `UTC`） | `{ timezone, days: Day[] }`，由舊到新、每天一筆（沒資料的天是 0），最後一筆是今天 | `tz` 不合法 → `40001` |
| GET | `/api/admin/draws` | `status`（可選）、`page`、`size` | `PageResult<AdminDrawResponse>`，依開獎時間由新到舊 | `status` 不合法 → `40001` |
| GET | `/api/admin/draws/{drawNo}` | | `AdminDrawDetailResponse` | `40400` |

```ts
// DashboardSummaryResponse
{
  from, to,                    // UTC ISO
  betAmount, payout, profit,   // profit = betAmount − payout（正數是系統賺）
  payoutRatio: number | null,  // payout ÷ betAmount，小數 4 位；沒有投注是 null
  signupBonus, dailyBonus,     // 發出的獎勵
  newUsers, bettors, tickets, lines,
  betTypes: [{ betType: 'SINGLE' | 'MULTIPLE' | 'BANKER', tickets, lines, amount }],  // 固定 3 筆
  jackpot: { drawNo, amount }  // 目前這期的彩池，跟區間無關
}
// DashboardTrendResponse.days[i]
{ date: '2026-12-29', betAmount, payout, profit, bonus /* 註冊 + 簽到 */, newUsers, bettors, tickets }
// AdminDrawResponse
{
  drawNo, status: 'OPEN' | 'CLOSED' | 'DRAWN' | 'SETTLED',
  openAt, closeAt, drawAt, drawnAt | null, settledAt | null,
  numbers: number[] | null,    // 開出的順序（不是由小到大）
  specialNumber: number | null,
  tickets, lines, betAmount, payout,   // payout 是已判獎的獎金（含還沒派彩的 WON）
  winnerCount: number | null,  // 結算完才有
  stuck: boolean
}
// AdminDrawDetailResponse
{ draw: AdminDrawResponse, poolAmount | null, jackpotWinners | null, jackpotRollover | null,
  tiers: [{ tier, lines, prize }],     // 結算完才有，否則 []
  betTypes: [...] }
```

- **時間怎麼算**：投注額、派彩、獎勵看「積分流水」的時間；注單數、注數、玩法、下注人數看「注單的下注時間」。所以某天的派彩可能是前一天下的注（結算在隔天）
- **分天**：`trend` 依 `tz` 分天（MongoDB `$dateToString` 的 `timezone`），前端傳瀏覽器的時區（`Intl.DateTimeFormat().resolvedOptions().timeZone`）；`summary` 不分天，「今天」由前端算好本地的 0 點轉成 UTC 傳 `from`
- **卡住**（`stuck`）：`OPEN` / `CLOSED` 過了開獎時間 1 分鐘、或 `DRAWN` 過了實際開獎時間 1 分鐘還沒結算（正常每秒對帳一次，幾秒內就會完成）
- **後端怎麼組**：各模組各自提供統計的 Service（`WalletStatsService`、`TicketStatsService`、`UserService.countRegistered / dailyRegistrations`、`DrawService.list / find`），後台的 `AdminDashboardService`、`AdminDrawService` 只負責組合；期數列表的注單加總是**一頁一次**聚合（`drawNo in [...]`），不是每期查一次
- `summary` 另外有 `adjustment`：後台手動調整的淨額（階段 C 加入）

## 階段 C 玩家管理與注單查詢（已完成）

全部要 `OPERATOR` 以上（`VIEWER` 是 `40300`）；寫入的操作都有審計。

| 方法 | 路徑 | Body / Query | 成功的 `data` | 錯誤 |
|---|---|---|---|---|
| GET | `/api/admin/players` | `keyword`、`disabled`（`true` / `false` / 不帶）、`page`、`size` | `PageResult<AdminPlayerResponse>`，依註冊時間由新到舊 | |
| GET | `/api/admin/players/{id}` | | `AdminPlayerDetailResponse` | `40400` |
| PATCH | `/api/admin/players/{id}` | `{ disabled: boolean }` | `AdminPlayerResponse` | `40001`、`40400` |
| POST | `/api/admin/players/{id}/kick` | 無 | `{ kicked: boolean }`（本來就沒登入是 `false`，不算錯） | `40400` |
| POST | `/api/admin/players/{id}/password` | `{ password }`（8–64 字元） | `{ kicked: boolean }` | `40001`、`40400` |
| POST | `/api/admin/players/{id}/adjustments` | `{ amount, reason, requestId }` | `{ balance, transaction }` | `40001`、`40000`（`amount` 是 0）、`40400`、`40902` 積分不足、`40906` 重送 |
| GET | `/api/admin/players/{id}/transactions` | `page`、`size` | `PageResult<AdminWalletTransactionResponse>`（含 `note`） | `40400` |
| GET | `/api/admin/tickets` | `userId`、`drawNo`、`status`、`betType`、`page`、`size` | `PageResult<AdminTicketResponse>`，依下注時間由新到舊，**不含** `lines` / `results` | `40001`（列舉值錯） |
| GET | `/api/admin/tickets/{id}` | | `AdminTicketResponse`，含每一注的 `lines` 和 `results` | `40400` |

```ts
// AdminPlayerResponse
{ id, username, nickname, balance, disabled, disabledAt | null, createdAt }
// AdminPlayerDetailResponse
{ player: AdminPlayerResponse, online, tickets, betAmount, payout, lastBetAt | null }
// AdminWalletTransactionResponse
{ id, type: 'SIGNUP_BONUS' | 'DAILY_BONUS' | 'BET' | 'PAYOUT' | 'ADJUSTMENT', amount, balanceAfter, refId, note | null, createdAt }
// AdminTicketResponse
{ id, userId, username | null, nickname | null, drawNo, betType, lineCount,
  numbers | null, bankers | null, legs | null,     // 複式的選號、膽拖的膽 / 拖
  cost, status: 'PENDING' | 'LOST' | 'WON' | 'PAID', payout, createdAt, settledAt | null,
  lines: number[][] | null, results: { matched, specialHit, tier | null, prize }[] | null }   // 只有詳情才有
```

- **搜尋**：`keyword` 比對帳號**開頭**（存的是小寫）、暱稱**包含**（不分大小寫），或剛好是完整的使用者 id；特殊字元當一般文字（後端會跳脫正規表示式）
- **停用**（`disabled: true`）：同時踢下線；被停用的人用正確密碼登入是 `40103`（跟管理員停用同一個碼，`ErrorCode.ACCOUNT_DISABLED`），密碼錯還是 `40101`。重新啟用後就能登入。**不能刪除玩家**
- **重設密碼**（2026-12-29 加入）：存新的密碼雜湊並**踢下線**，玩家要用新密碼重新登入；審計 `PLAYER_RESET_PASSWORD` 只記 `{ passwordReset: true }`，密碼不回傳、不寫日誌（request 的 `toString` 也遮掉）。後台不能新增玩家（玩家自己在遊戲端註冊）
- **踢下線**：刪掉 Redis 的 session，玩家下一個請求是 `40100`；另外推 WebSocket `/user/queue/session` 的 `{ type: "KICKED" }`（遊戲端目前會略過）
- **調整積分**：寫一筆 `ADJUSTMENT` 流水，`amount` 正數加、負數扣（絕對值最多 1,000,000），扣到不夠是 `40902`；`reason` 1–100 字，存在流水的 `note`，**玩家自己的流水 API 不回傳**。`requestId` 是前端每次開啟調整視窗產生的 UUID，存成流水的 `refId`（跟 `type` 有唯一索引）：雙擊、網路重送都只會調整一次，第二次是 `40906`
- **審計動作**：`PLAYER_UPDATE`（`detail: { disabled }`）、`PLAYER_KICK`（`{ kicked }`）、`PLAYER_ADJUST_POINTS`（`{ amount, reason }`）
- 新索引：`tickets` 的 `status_createdAt`、`createdAt`（不帶玩家 / 期數查詢時用）

## 階段 D 遊戲設定、維護模式、公告（已完成）

### 遊戲設定（有版本、下一期生效）

| 方法 | 路徑 | 角色 | Body | 成功的 `data` | 錯誤 |
|---|---|---|---|---|---|
| GET | `/api/admin/settings` | 任何 | | `{ latest, currentDraw: { drawNo, settingsVersion }, structural }` | |
| GET | `/api/admin/settings/history` | 任何 | `page`、`size` | `PageResult<GameSettingsResponse>`，版本由新到舊 | |
| PUT | `/api/admin/settings` | `SUPER_ADMIN` | `{ prizes, betting, bonuses }`（三組都要帶） | `GameSettingsResponse`（新的版本） | `40001`（`field` 像 `prizes.second`）、`40004` 欄位之間不合理 |

```ts
// GameSettingsResponse
{
  version: number, createdAt: string, createdBy: string | null,   // 建立的管理員帳號；version 1 是 null（從設定檔建的）
  prizes:  { jackpotFloor, jackpotRatePercent, second, third, fourth, fifth, sixth, seventh },
  betting: { maxLines, maxMultipleNumbers, maxBankerLines },
  bonuses: { signupBonus, dailyBonus }
}
// structural（唯讀，只能改 application.properties）
{ maxNumber, pointsPerBet, drawIntervalSeconds, bettingCutoffSeconds }
```

- **可以改的**：獎金（頭獎保底、彩池比例、二～七獎）、下注上限（單式注數、複式號碼數、膽拖注數）、獎勵（註冊、簽到）。**不能改的**：球數、每注積分、開獎間隔、截止秒數（期數編號、統計、號碼範圍都依賴它們）
- **存成新版本、不覆蓋**：`game_settings` 集合，`version` 每次 +1，舊版本留著。第一次啟動時從 `app.prize.*` / `app.betting.*` / `app.wallet.*` 建 version 1
- **下一期生效**：每一期開放時記下當時的最新版本（`Draw.settingsVersion`），**這一期的下注上限、結算獎金、彩池都照那個版本**；所以改了獎金，已經開放、還沒結算的期不受影響。`currentDraw.settingsVersion` 跟 `latest.version` 不同時，表示新設定等下一期才生效。這個功能上線前的期數沒有 `settingsVersion`，當成 version 1
- **獎勵立刻生效**：下一個註冊、下一次簽到就用新的
- **欄位之間的規則**（`40004`，`msg` 說明是哪一條）：二～七獎由高到低、頭獎保底比二獎高、七獎比一注的成本高（中了不虧）、複式號碼數少於球數
- **遊戲端**：`GET /api/game/rules` 回的是**目前這一期**的獎金和上限 + **最新**的獎勵，所以玩家看到的規則一定是現在下注適用的

### 維護模式

| 方法 | 路徑 | 角色 | Body | 成功的 `data` |
|---|---|---|---|---|
| GET | `/api/system/status` | 不用登入 | | `{ enabled, messageZh, messageEn, updatedAt }` |
| GET | `/api/admin/maintenance` | `OPERATOR` | | 同上 |
| PUT | `/api/admin/maintenance` | `OPERATOR` | `{ enabled, messageZh?, messageEn? }`（說明最多 200 字） | 同上 |

- 維護中**只停止下注**：`POST /api/tickets` 回 `50301`；同一個 `idempotencyKey` 的重送仍然回原本的注單。開獎、結算、派彩、登入、看紀錄都照常
- 開關或說明改了會推 `/topic/system` 的 `{ type: "MAINTENANCE" }`；後端的狀態快取 3 秒

### 公告

| 方法 | 路徑 | 角色 | Body | 成功的 `data` | 錯誤 |
|---|---|---|---|---|---|
| GET | `/api/announcements` | 不用登入 | | `AnnouncementResponse[]`，現在該顯示的（最多 20 則），置頂的在前、再依開始時間新的在前 | |
| GET | `/api/admin/announcements` | `OPERATOR` | `page`、`size` | `PageResult<AnnouncementResponse>`，全部，依建立時間由新到舊 | |
| POST | `/api/admin/announcements` | `OPERATOR` | `AnnouncementRequest` | `AnnouncementResponse` | `40001`、`40000`（結束不晚於開始） |
| PUT | `/api/admin/announcements/{id}` | `OPERATOR` | `AnnouncementRequest`（整筆取代） | `AnnouncementResponse` | 同上、`40400` |
| DELETE | `/api/admin/announcements/{id}` | `OPERATOR` | | `null` | `40400` |

```ts
// AnnouncementRequest
{ titleZh /* 1–60 */, titleEn? /* ≤60 */, contentZh /* 1–1000，純文字，換行是 \n */, contentEn? /* ≤1000 */,
  startAt? /* 不帶 = 現在 */, endAt? /* 不帶 = 沒有結束 */, pinned? /* 不帶 = false */ }
// AnnouncementResponse：上面的欄位 + id、createdAt、updatedAt；英文沒填是 null（遊戲端就顯示中文）
```

- 有新增 / 修改 / 刪除會推 `/topic/system` 的 `{ type: "ANNOUNCEMENTS" }`
- 公告可以刪除（不是金流資料）；刪除也有審計

### 審計動作

`SETTINGS_UPDATE`（`target` 是新的版本號，`detail` 是整份設定）、`MAINTENANCE_UPDATE`（`{ enabled, messageZh }`）、`ANNOUNCEMENT_CREATE` / `UPDATE`（`{ titleZh, startAt, endAt, pinned }`）、`ANNOUNCEMENT_DELETE`

## 階段 E 報表與 CSV 匯出（已完成）

### 報表（JSON，任何角色）

| 方法 | 路徑 | Query | 成功的 `data` |
|---|---|---|---|
| GET | `/api/admin/reports/daily` | `from`、`to`（`2026-12-01` 這種日期，**含頭尾**，依 `tz`）、`tz` | `{ timezone, from, to, days: Day[], totals }`；最多 366 天 |
| GET | `/api/admin/reports/draws` | `from`、`to`、`tz`、`page`、`size`（預設 50） | `PageResult<DrawReportRow>`，開獎時間由舊到新；最多 31 天 |

```ts
// DailyReportResponse.days[i]（totals 一樣，少了 date）
{ date, betAmount, payout, profit, payoutRatio: number | null, signupBonus, dailyBonus, adjustment,
  newUsers, bettors, tickets, lines }
// DrawReportRow
{ drawNo, status, drawAt, numbers | null, specialNumber | null, tickets, lines, betAmount, payout, profit,
  winnerCount | null, poolAmount | null, jackpotWinners | null, jackpotRollover | null, settingsVersion }
```

- `from` 晚於 `to`、超過天數上限 → `40000`；日期格式錯 → `40001`（`rule = typeMismatch`）
- `totals.bettors` 是**整段去重**（同一個人兩天都下注只算一次），不是每天加總
- 儀表板的趨勢圖跟每日報表是同一份計算（`AdminReportService.dailyRows`）

### CSV 匯出

| 路徑（都是 GET） | 角色 | 條件 |
|---|---|---|
| `/api/admin/exports/daily-report` | 任何 | `from`、`to`（同每日報表；最後一列是合計） |
| `/api/admin/exports/draw-report` | 任何 | `from`、`to`（同每期報表） |
| `/api/admin/exports/tickets` | `OPERATOR` | 同 `GET /api/admin/tickets` |
| `/api/admin/exports/players` | `OPERATOR` | 同 `GET /api/admin/players` |
| `/api/admin/exports/players/{id}/transactions` | `OPERATOR` | （含調整原因 `note`） |
| `/api/admin/exports/audit-logs` | `SUPER_ADMIN` | 同 `GET /api/admin/audit-logs` |

- 共用參數：`tz`（時間欄位轉成這個時區，格式 `yyyy-MM-dd HH:mm:ss`，預設 UTC）、`lang`（欄位標題：`en` 開頭是英文，其他是中文）
- 回應：`text/csv; charset=UTF-8`，開頭有 **UTF-8 BOM**（Excel 才不會亂碼），`Content-Disposition: attachment; filename="tickets-20261229-1236.csv"`
- **最多 10,000 筆**，超過只匯出前面的；回應標頭 `X-Export-Total`（符合的總數）、`X-Export-Rows`（實際筆數）、`X-Export-Truncated`（`true` / `false`）
- 失敗時（權限、參數錯）回的是一般的 `{ code, msg, data }` JSON，不是 CSV；前端用 `responseType: "blob"` 下載時要判斷 `Content-Type`
- **i18n 的例外**：CSV 是檔案，前端翻譯不了標題，所以標題由後端依 `lang` 輸出；欄位的值照 API 的代碼（`SINGLE`、`PAID`…）
- **CSV 公式注入**：文字欄位開頭是 `=` `+` `-` `@` 時前面加 `'`（例如暱稱取成 `=HYPERLINK(...)`，Excel 打開不會被當成公式）；數字照原樣
- **審計**：每次匯出（含失敗）記 `EXPORT_CSV`，`detail` 是報表名稱和條件（匯出的資料含個資）

## 機器人玩家（已完成）

原本的 `tools/bot-players/bots.mjs`（要開著電腦跑的 Node 腳本）搬進後端的 `bots` 模組，由後台開關。

| 方法 | 路徑 | 角色 | Body | 成功的 `data` |
|---|---|---|---|---|
| GET | `/api/admin/bots` | `SUPER_ADMIN` | | `{ config: { enabled, count, updatedAt, updatedBy }, status }` |
| PUT | `/api/admin/bots` | `SUPER_ADMIN` | `{ enabled, count }`（1～100） | 同上 |

```ts
// status
{ alive: boolean,              // 背景工作最近 5 秒有跑（後端用 app.scheduling.enabled=false 啟動時是 false）
  lastTickAt, rosterSize,
  currentDraw: { drawNo, planned, pending, placed, skipped, failed, lines, amount } | null,
  events: BotEvent[] }         // 最近 200 則，新的在前；只在記憶體，重啟歸零
// BotEvent：文字由前端依 type 組
{ at, type, drawNo?, username?, nickname?, lines?, amount?, balance?, count?, errorCode? }
// type：ROSTER、DAILY_BONUS、DRAW_PLANNED、DRAW_TOO_LATE、BET、SKIP_BALANCE、SKIP_CLOSED、SKIP_MAINTENANCE、SKIP_DISABLED、FAIL、DRAW_DONE、STOPPED
```

- **玩法**：每次下注依玩家類型抽玩法（複式 / 膽拖的機率：休閒 10% / 5%、常客 20% / 15%、大戶 25% / 25%，其他是單式）。複式取「展開注數不超過想下的注數、積分夠、號碼數不超過上限」裡最大的（最少 7 個號碼）；膽拖的膽 1～4 個，拖照同樣規則取最多（不超過膽拖注數上限）；幸運號碼型的膽優先用幸運號碼。積分不夠最小的組合就改下單式。後台動態會顯示玩法（`BotEvent.betType`）
- **其他行為跟舊腳本一樣**（舊腳本只下單式）：新的一期開放時依玩家類型的機率決定誰下注（休閒 65%、常客 60%、大戶 80%），時間隨機分散在「開放後 3 秒 ～ 截止前 5 秒」；注數照類型隨機（5–10 / 10–20 / 20–30），積分不夠就少下、超過這期的單式上限就照上限；跨 UTC 日時全部簽到。玩家類型、選號習慣、幸運號碼依編號固定，**演算法照搬（Mulberry32），同一個編號跟舊腳本是同一種玩家**（`BotProfileTest` 用 JS 算出的值對照）
- **直接呼叫 Service 下注**，不經過 HTTP、不登入，所以不用 Redis session（省 Upstash 指令數）；但一樣受維護模式、截止時間、下注上限、餘額限制。被後台停用的機器人帳號會略過
- **設定存在資料庫**（`bot_config`），後端重啟後照原本的狀態繼續；每秒讀一次，改了最晚 1 秒生效；停止時還沒送出的下注會取消
- **自己的執行緒**（`BotRunner`），不佔 `@Scheduled` 那 2 條給開獎、結算的執行緒；測試（`app.scheduling.enabled=false`）不啟動
- **只適合單台後端**：狀態在記憶體，多台時每台都會跑一份
- **Render 免費方案還是會休眠**：15 分鐘沒有外部請求就睡，後端裡的排程不算請求，機器人也會跟著停 → 要用 UptimeRobot / cron-job.org 定時打 `/actuator/health`

### 機器人帳號、排除機器人

- `User.bot`：機器人帳號。後台的機器人建帳號時標上；舊腳本建的 `bot_001`…在後端啟動時一次標好（`AuthService.markLegacyBots`）
- **`bot_` + 三位數字保留給機器人**：玩家註冊這種帳號是 `40901`（不然真人會被當成機器人排除）
- `GET /api/admin/players` 多了 `bot`（`true` 只看機器人、`false` 只看真人），回應多了 `bot` 欄位；玩家 CSV 多一欄「機器人」
- `GET /api/admin/dashboard/summary`、`/dashboard/trend`、`/reports/daily`、`/exports/daily-report` 多了 `excludeBots`（預設 `false`）：不算機器人的流水、注單、註冊；彩池照常。期數監控、每期報表、排行榜不排除
- 審計動作 `BOTS_UPDATE`（`{ enabled, count }`）

### 原本的腳本

`tools/bot-players/bots.mjs` 留著，當成「像真人一樣打 HTTP API」的壓力測試工具；平常用後台的機器人。兩個同時開會用到同一批帳號（`bot_001`…），不要同時開。

## 開獎權重與指定號碼（已完成）

### 開獎權重（線上可以用，公開）

| 方法 | 路徑 | 角色 | Body | 成功的 `data` |
|---|---|---|---|---|
| PUT | `/api/admin/settings/draw-weights` | `SUPER_ADMIN` | `{ weights: number[] \| null }` | `GameSettingsResponse`（多了 `drawWeights`） |

- `GameSettings.drawWeights`：每個號碼的權重（index 0 是號碼 1，0～100，0 = 不會開出），`null` = 等機率。長度要等於球數、至少 7 個大於 0，否則 `40004`；全部一樣會存成 `null`
- **跟獎金一樣有版本、下一期生效**：存成新的版本（其他設定沿用）；`PUT /api/admin/settings` 改獎金時會沿用目前的權重，不會洗掉。每一期照它開放時的版本開獎
- **抽法**：依權重一個一個抽、抽過的拿掉再抽（前 6 個正碼、第 7 個特別號碼），亂數一樣是 `SecureRandom`
- **公開**：`GET /api/game/rules` 多了 `drawWeights: [{ number, weight, mainChance }] | null`（這一期的版本）。`mainChance` 是開成正碼的機率，沒有簡單公式，用固定種子模擬 20 萬次估算（同一組權重只算一次）。遊戲端規則頁有「本期開獎權重」區塊，獎級表下面註明「中獎機率是等機率時的值」
- 後台：遊戲設定頁的「開獎權重」卡片（任何角色看，`SUPER_ADMIN` 改），編輯時在瀏覽器模擬 2 萬次預覽機率
- 審計動作 `DRAW_WEIGHTS_UPDATE`（detail 是整組權重，或 `"uniform"`）

### 指定開獎號碼（只有本機 / 測試）

| 方法 | 路徑 | 角色 | Body | 成功的 `data` |
|---|---|---|---|---|
| GET | `/api/admin/draw-overrides` | `SUPER_ADMIN` | | `{ overrides: [{ drawNo, numbers, specialNumber, createdAt }], upcoming: string[], maxNumber }` |
| PUT | `/api/admin/draw-overrides/{drawNo}` | `SUPER_ADMIN` | `{ numbers (6 個), specialNumber }` | 指定的內容 |
| DELETE | `/api/admin/draw-overrides/{drawNo}` | `SUPER_ADMIN` | | `true` / `false` |

- 測頭獎動畫、派彩用：指定的那一期開出這組號碼（`Draw.manualNumbers = true`，期數監控標「指定」）；比權重優先
- **開關 `app.draw.manual-numbers-enabled`**：程式預設 `false`；`application.properties`（本機、測試）是 `true`；`application-cloud.properties`（Render）是 `false`。關掉時 Controller 不註冊（`@ConditionalOnProperty`，呼叫是 `40400`），而且開獎時**不會讀** `draw_overrides`（資料庫裡就算有也不用；`DrawOverrideDisabledIntegrationTest` 驗證）
- 號碼要 6 + 1 個、在範圍內、不重複，期號格式 `yyyyMMdd-0000`，否則 `40000`；已經開獎的期是 `40903`。還沒建的未來期也可以指定
- 後台：期數監控頁下面的「指定開獎號碼」卡片，`GET` 回 `40400` 時整塊不顯示
- 審計動作 `DRAW_OVERRIDE_SET`、`DRAW_OVERRIDE_DELETE`

## 資料清理（已完成）

Atlas 免費版只有 512 MB，機器人每 5 分鐘下一輪注，注單（一張約 2.4 KB，大部分是 `lines` / `results`）和流水會一直長。新的 `cleanup` 模組負責清理，後台選單「資料清理」（`SUPER_ADMIN`）。

| 方法 | 路徑 | 角色 | Body | 成功的 `data` |
|---|---|---|---|---|
| GET | `/api/admin/cleanup` | `SUPER_ADMIN` | | `{ config, usage, preview, running, lastRun }` |
| PUT | `/api/admin/cleanup` | `SUPER_ADMIN` | `{ autoEnabled, retentionDays (7–365), thresholdPercent (50–95), quotaMb }` | 同上 |
| POST | `/api/admin/cleanup/run` | `SUPER_ADMIN` | | 同上（`running: true`）；已經在跑是 `40907` |

- **只清機器人**（`User.bot`）、**已結算**、**超過保留天數**（預設 14 天）的注單，和它們的 `BET` / `PAYOUT` 流水。真人的資料、還沒結算的注單、註冊 / 簽到 / 調整流水都不動（後者靠 `type + refId` 唯一索引防重複領取，刪了可能再領一次）。錢包餘額存在 `wallets`，不受影響
- **刪之前存摘要**：每個 UTC 小時一筆，`ticket_rollups`（各玩法的注單數、注數、金額 + 那一小時下過注的 `userIds`）、`wallet_rollups`（各種流水的加總）。`TicketStatsService` / `WalletStatsService` 算儀表板、趨勢圖、每日報表時會加回去，**數字跟清理前一樣**，下注人數也能跨小時去重（`CleanupServiceIntegrationTest` 驗證清理前後一模一樣）。摘要只有機器人的資料，所以「排除機器人」時不加
- **清掉就查不到的**：注單查詢、每期報表、期數詳情的玩法統計、每期中獎名單（遊戲端）裡那幾期的機器人部分；機器人的積分紀錄、最近 10 次中獎。半小時時區（例如印度）的每日報表會有一點誤差（摘要是整點）
- **一次一小時、同一個交易**：摘要 `$inc` 上去和刪除一起 commit，中途失敗不會重複算或少算；同一小時分兩次清也會加在一起
- **自動清理**：`CleanupScheduler` 用自己的執行緒，啟動 3 分鐘後、之後每 60 分鐘檢查一次；`autoEnabled` 開著而且 用量 ≥ 門檻（預設 80%）才清。測試（`app.scheduling.enabled=false`）不啟動
- **手動清理**：後台按「立即清理」在背景跑（避免 Vercel 轉發逾時），頁面每 3 秒讀一次直到 `running: false`
- **用量** = `dbStats` 的 `dataSize + indexSize`（未壓縮，比較保守）；另外列出 `storageSize` 和各集合大小（`$collStats`，查不到就只有筆數）。刪掉資料後 `dataSize` 會馬上變小，磁碟空間（`storageSize`）和索引不一定會馬上縮，但會留給之後的寫入用
- 設定和最後一次結果存在 `cleanup_config`（`_id: "main"`）；審計動作 `CLEANUP_UPDATE`（設定）、`CLEANUP_RUN`（清理前預估的 `{ tickets, transactions, cutoff }`）

## 後端步驟

| 步驟 | 內容 | 新學的東西 |
|---|---|---|
| A1 ✅ | `Admin` model、Repository、啟動時建立第一個管理員 | `ApplicationRunner`、設定類別 |
| A2 ✅ | 管理員登入、JWT、Redis session、cookie、第二條 filter chain | 多條 `SecurityFilterChain`、`securityMatcher`、`@Order` |
| A3 ✅ | 角色權限 + 管理員帳號管理 API | `@EnableMethodSecurity`、`@PreAuthorize` |
| A4 ✅ | 審計日誌 | 自訂註解 + AOP 切面 |
| B1 ✅ | 儀表板 | 依日期分組的聚合、跨模組組合 |
| B2 ✅ | 期數監控 | 多條件分頁查詢 |
| C1 ✅ | 玩家管理：搜尋、停用、踢下線、調整積分 | 正規表示式跳脫、交易 + 唯一索引做冪等 |
| C2 ✅ | 注單查詢 | 列表 / 詳情分開回傳，避免一次回太多資料 |
| D1 ✅ | 遊戲設定：版本、下一期生效 | 設定快照（每期記版本）、只新增的版本表、記憶體快取 |
| D2 ✅ | 維護模式、公告 | WebSocket 推播、時間區間查詢 |
| E1 ✅ | 每日報表、每期報表 | 共用的依天彙總、整段去重 |
| E2 ✅ | CSV 匯出 | RFC 4180、UTF-8 BOM、CSV 公式注入、檔案下載的回應標頭 |
| 機器人 ✅ | 把 tools 的腳本搬進後端、後台開關 | 自己的執行緒（ScheduledExecutorService）、可測試的時間（傳入 now）、移植固定種子亂數 |
