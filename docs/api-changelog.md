# API 變更記錄（前後端交接）

前端、後端在不同對話裡開發，這份文件是兩邊的**交接記錄**。

- **後端**：每次新增、修改、刪除 API，在最上面加一筆，並重新匯出 `docs/api/openapi.json`。
- **前端**：每次開始工作先看這裡，然後重新生成類型。
- 需要對方配合的事，標註 **【待前端】** 或 **【待後端】**，完成後改成 **【已完成】**。

格式：

```
## YYYY-MM-DD
- 【新增 / 修改 / 刪除】METHOD /api/xxx：說明
  - 前端要做什麼：……
```

---

## 2026-12-29（開獎權重、指定開獎號碼）
- 【修改】`GET /api/game/rules` 多了 `drawWeights: [{ number, weight, mainChance }] | null`：後台設了開獎權重時，這一期每個號碼的權重和開成正碼的機率；`null` = 等機率（預設）
  - 【已完成】（遊戲端，同一天）規則頁加「本期開獎權重」區塊、獎級表註明機率是等機率時的值；規則的查詢改成最多 1 分鐘重新拿一次（原本整個 session 只拿一次，權重、獎金換期後看不到）
- 【新增】`PUT /api/admin/settings/draw-weights`（`SUPER_ADMIN`）；`GameSettingsResponse` 多了 `drawWeights`
- 【新增】`GET / PUT / DELETE /api/admin/draw-overrides`（`SUPER_ADMIN`，**只有本機 / 測試**，線上不存在）；`AdminDrawResponse` 多了 `manualNumbers`
- 新的審計動作 `DRAW_WEIGHTS_UPDATE`、`DRAW_OVERRIDE_SET`、`DRAW_OVERRIDE_DELETE`；細節見 [admin.md「開獎權重與指定號碼」](admin.md#開獎權重與指定號碼已完成)。已匯出 `openapi.json`

## 2026-12-29（機器人也下複式、膽拖）
- 機器人依玩家類型的比例下單式、複式、膽拖（見 [admin.md「機器人玩家」](admin.md#機器人玩家已完成)）；遊戲端、彈幕、報表的玩法佔比會開始出現機器人的複式、膽拖
- 【修改】`GET /api/admin/bots` 的 `status.events[]` 多了 `betType`（`BET` 才有）；已匯出 `openapi.json`，後台已更新

## 2026-12-29（後台：資料清理）
- 【新增】`GET / PUT /api/admin/cleanup`、`POST /api/admin/cleanup/run`（`SUPER_ADMIN`）：資料庫用量、自動清理設定、立即清理；細節見 [admin.md「資料清理」](admin.md#資料清理已完成)。已匯出 `openapi.json`
- 新的錯誤碼 `40907`（清理正在進行中）、審計動作 `CLEANUP_UPDATE`、`CLEANUP_RUN`；後台前端已加翻譯
- 只清**機器人**超過 14 天的已結算注單和下注 / 派彩流水，清之前存每小時摘要，儀表板和每日報表數字不變
- 遊戲端：API 不變。清掉的那幾期，`GET /api/draws/{drawNo}/winners` 不會再列出機器人；機器人的積分紀錄只剩最近 14 天

## 2026-12-29（彈幕：下注、中獎即時推播）
- 【新增】WebSocket topic `/topic/feed`（不用登入）：`{ type: "BET" | "WIN", at, drawNo, nickname, betType, lines, amount, tier }`
  - `BET`：有人下注成功（`lines` 注數、`amount` 投注額）；重送同一張注單不會再推
  - `WIN`：一期結算完，依獎金由高到低推前 20 名（`tier` 最高獎級、`lines` 中了幾注、`amount` 這期總獎金）。**後端結算完就推（開獎後 1～2 秒），前端要等這期的開獎動畫播完才顯示**
  - 只有公開資訊（暱稱），沒有帳號、使用者 id、選的號碼；機器人的下注也會推
- 後端：下注、結算發出 Spring 應用程式事件（`TicketPlacedEvent`、`DrawSettledEvent`），新的 `feed` 模組聽了再推；推播失敗不影響下注和結算
- 【已完成】（遊戲端，同一天）`features/draw/Danmaku.tsx`：桌面疊在 3D 舞台上（3 行）、手機在頂部卡片下面一條（1 行）；右上角開關

## 2026-12-29（後端：後台重設玩家密碼）
- 【新增】`POST /api/admin/players/{id}/password`（`OPERATOR` 以上）：body `{ password }`（8–64 字元），重設後把玩家踢下線，回 `{ kicked }`；已匯出 `openapi.json`
- 新的審計動作 `PLAYER_RESET_PASSWORD`（detail 只有 `passwordReset: true`）
- 遊戲端不受影響（被踢下線的玩家下一個請求是 `40100`，跟踢下線一樣）
- 【已完成】（後台前端，同一天）玩家詳情頁的「重設密碼」

## 2026-12-29（後端：機器人玩家搬進後台）
- 【新增】`GET` / `PUT /api/admin/bots`（`SUPER_ADMIN`）：開始 / 停止、數量 1～100、這期進度、最近動態；細節見 [docs/admin.md](admin.md)「機器人玩家」；已匯出 `openapi.json`
- 【修改】`GET /api/admin/players` 多了 `bot` 篩選、回應多了 `bot`；儀表板 `summary` / `trend`、`/reports/daily`、`/exports/daily-report` 多了 `excludeBots`
- 【修改】**玩家註冊**：`bot_` + 三位數字（`bot_001`～`bot_999`，不分大小寫）保留給機器人，註冊回 `40901`（帳號已被使用），前端不用改
- 新的審計動作 `BOTS_UPDATE`
- `tools/bot-players` 的腳本改成壓力測試用；平常用後台的機器人，兩個不要同時開
- 【已完成】（後台前端，同一天）機器人頁、玩家列表的機器人標籤 / 篩選、儀表板和報表的「排除機器人」開關

## 2026-12-29（後端階段 E：報表、CSV 匯出；後台 A～E 全部完成）
- 【新增】`GET /api/admin/reports/daily`、`GET /api/admin/reports/draws`（任何角色）
- 【新增】CSV 匯出 `GET /api/admin/exports/{daily-report, draw-report, tickets, players, players/{id}/transactions, audit-logs}`，權限跟對應的頁面一樣，細節見 [docs/admin.md](admin.md)「階段 E」；已匯出 `openapi.json`
- 新的審計動作 `EXPORT_CSV`
- 遊戲端不受影響
- 【已完成】（後台前端，同一天）報表頁（每日 / 每期、合計、匯出）、注單 / 玩家 / 玩家流水 / 審計日誌的「匯出 CSV」按鈕

## 2026-12-29（後端階段 D：遊戲設定、維護模式、公告）
- 【新增】後台 `/api/admin/settings`（看：任何角色；改：`SUPER_ADMIN`）、`/api/admin/maintenance`、`/api/admin/announcements/**`（`OPERATOR`），細節見 [docs/admin.md](admin.md)「階段 D」；已匯出 `openapi.json`
- 【新增】公開（不用登入）：`GET /api/system/status`（維護模式）、`GET /api/announcements`（現在該顯示的公告）
- 【修改】`GET /api/game/rules` 的獎金、下注上限、獎勵**不再是固定的**：後台改了獎金 / 上限，下一期開放時這裡才變；獎勵立刻變。前端本來就是讀這支 API，不用改，但**不要把規則快取太久**（換期時重新抓一次就好）
- 新的錯誤碼：`50301` 系統維護中，暫停下注（`POST /api/tickets`）、`40004` 設定不合理（後台）
- 新的 WebSocket topic `/topic/system`：`{ type: "MAINTENANCE" }`（重新抓 `/api/system/status`）、`{ type: "ANNOUNCEMENTS" }`（重新抓 `/api/announcements`）
- 【待前端】（遊戲端）
  1. **維護橫幅**：啟動時打 `GET /api/system/status`，訂閱 `/topic/system`；`enabled` 時在畫面上方顯示橫幅（`messageZh` / `messageEn`，空的就顯示預設文字「系統維護中，暫停下注」/ "Under maintenance. Betting is paused."），並把下注按鈕停用。開獎、紀錄照常
  2. **`ApiErrors` 加 `50301`**：「系統維護中，暫停下注」/ "Under maintenance. Betting is paused."（橫幅還沒更新就送出下注時會收到）
  3. **公告**：打 `GET /api/announcements`（收到 `ANNOUNCEMENTS` 時重新抓），依語系顯示 `titleZh` / `titleEn`、`contentZh` / `contentEn`（英文是 `null` 就顯示中文）；內容是純文字，換行是 `\n`，**不要用 `v-html` / `dangerouslySetInnerHTML`**。`pinned` 的放最前面（後端已排好）
- 【已完成】（後台前端，同一天）遊戲設定頁（目前版本、這一期用的版本、修改、歷史）、系統頁（維護模式開關、公告的新增 / 修改 / 刪除）

## 2026-12-29（後端階段 C：玩家管理、注單查詢）
- 【新增】後台 `/api/admin/players/**`（搜尋、詳情、停用、踢下線、調整積分、流水）、`/api/admin/tickets/**`（查詢、詳情），都要 `OPERATOR` 以上，細節見 [docs/admin.md](admin.md)「階段 C」；已匯出 `openapi.json`
- 【修改】`DashboardSummaryResponse` 多了 `adjustment`（手動調整的淨額）
- 【修改】錯誤碼 `40103` 的名字從 `ADMIN_DISABLED` 改成 `ACCOUNT_DISABLED`（代碼不變），**玩家被停用時登入也會收到 `40103`**
- 新的錯誤碼 `40906` 這筆積分調整已經送出過（後台）
- 【待前端】（遊戲端）兩件小事，不做也不會壞：
  1. `ApiErrors` 加 `40103`：「這個帳號已被停用」/ "This account has been disabled"（被停用的玩家登入時顯示；現在會顯示成未知錯誤）
  2. 積分紀錄的 `type` 多了 `ADJUSTMENT`（後台手動調整），`Wallet.type` 的 select 加一項「系統調整」/ "Adjustment"（現在會落到 `other {其他}`）
  - 可選：被後台踢下線時，WebSocket `/user/queue/session` 會收到 `{ type: "KICKED" }`；現在 `SessionGuard` 會略過它，玩家下一個請求收到 `40100` 才會導去登入頁
- 【已完成】（後台前端，同一天）玩家管理（搜尋、詳情、停用 / 啟用、踢下線、調整積分、流水、注單）、注單查詢（條件篩選、每一注的號碼與結果）

## 2026-12-29（後端階段 B：儀表板、期數監控）
- 【新增】`GET /api/admin/dashboard/summary`、`GET /api/admin/dashboard/trend`、`GET /api/admin/draws`、`GET /api/admin/draws/{drawNo}`（任何角色，唯讀），細節見 [docs/admin.md](admin.md)「階段 B 儀表板與期數監控」；已匯出 `openapi.json`
- `summary` 的 `from`、`to` 必填；`trend` 要傳瀏覽器的時區 `tz`（不傳是 UTC 分天）
- 期數的 `numbers` 是開出的順序，要由小到大顯示請自己排序（遊戲端原本的 `DrawResponse` 也是這樣）
- 遊戲端不受影響：只在 wallet / betting / account / draw 模組加了統計用的方法，玩家的 API 沒變
- 【已完成】（後台前端，同一天）儀表板（今天 / 7 天 / 30 天的總覽、玩法佔比、趨勢圖）、期數監控（狀態篩選、卡住標示、每 10 秒自動更新、單期詳情）

## 2026-12-29（後端 A4：審計日誌；階段 A 完成）
- 【新增】`GET /api/admin/audit-logs`（只有 `SUPER_ADMIN`），條件 `action`、`actorId`、`success`、`from`、`to`，細節見 [docs/admin.md](admin.md)「A4 審計日誌」；已匯出 `openapi.json`
- 動作代碼 `ADMIN_LOGIN`、`ADMIN_CREATE`、`ADMIN_UPDATE`，翻譯在前端；`detail` 的 key 依動作不同（表格在 docs/admin.md）
- 後端新依賴 `spring-boot-starter-aspectj`（AOP）；cloud profile 加了 `server.forward-headers-strategy=native`，上線時審計的 IP 才是使用者的
- 【已完成】（後台前端，同一天）審計日誌頁：篩選（動作、結果、時間範圍）、分頁、展開看內容

## 2026-12-29（後端 A3：角色權限、管理員帳號）
- 【新增】`GET /api/admin/admins`、`POST /api/admin/admins`、`PATCH /api/admin/admins/{id}`（只有 `SUPER_ADMIN`），細節見 [docs/admin.md](admin.md)「A3 角色權限與管理員帳號」；已匯出 `openapi.json`
- 【修改】`AdminResponse` 多了 `enabled`、`createdAt`（login、`/me` 也會回傳，只是新增欄位）
- 新的錯誤碼 `40905` 不能修改自己的角色、狀態或密碼，請加翻譯；`40300` 現在後台真的會出現了（角色不夠）
- 改角色、停用、重設密碼會讓對方立刻登出（對方下次請求 `40100`）
- 【已完成】（後台前端，同一天）管理員帳號頁：列表、建立、編輯（名稱、角色、啟用、重設密碼），選單只有 `SUPER_ADMIN` 看得到

## 2026-12-29（後端 A2：管理員登入）
- 【新增】`POST /api/admin/auth/login`、`POST /api/admin/auth/logout`、`GET /api/admin/auth/me`，細節見 [docs/admin.md](admin.md)「A2 管理員登入的契約」；已匯出 `openapi.json`，後台前端 `npm run gen:api`
  - cookie `tl_admin_token`：`HttpOnly`、`SameSite=Lax`、`Path=/api/admin`、8 小時（不會自動延長）
  - 新的錯誤碼 `40103` 帳號已停用（密碼正確才會出現），請加翻譯
  - 玩家的 `tl_token` 打 `/api/admin/**` 是 `40100`；管理員的 token 也不能當玩家用
- 本機要有管理員：啟動後端時設 `ADMIN_BOOTSTRAP_USERNAME`、`ADMIN_BOOTSTRAP_PASSWORD`（至少 12 個字元），`admins` 是空的才會建立
- 遊戲端不受影響：玩家的 API、cookie 都沒變
- 【已完成】（後台前端，2026-12-29）Element Plus / vue-i18n / Pinia / Router 初始化、側邊選單 + 頂欄版面、登入頁、axios 封裝與攔截器、路由守衛、zh-TW / en 切換；目錄結構寫在 `admin/CLAUDE.md`。原本的待辦：照契約先做：登入頁、Pinia 的管理員狀態、啟動時打 `/me`、axios 攔截器（`40100`、`40102` → 清狀態導去登入；`40300` → 沒權限），錯誤碼 `40001`、`40101`、`40103` 的 zh-TW / en 翻譯

## 2026-10-25（規劃：後台管理，後台前端改成獨立的 Vue 專案）
- 後台管理開始做（階段 3），設計在 [docs/admin.md](admin.md)：管理員是獨立的 `admins` 集合、三級角色 `VIEWER` / `OPERATOR` / `SUPER_ADMIN`、獨立的登入 cookie `tl_admin_token`、審計日誌；這一輪後端做階段 A（登入、權限、管理員帳號、審計）+ B（儀表板、期數監控，唯讀）
- **後台前端不放在 Next.js 裡**，改成根目錄的獨立專案 `admin/`：**Vite + Vue 3 + TypeScript + Element Plus + vue-i18n + Pinia + Vue Router + axios**，本機 http://localhost:3200，做 zh-TW / en 的 i18n
- **接後端的方式**（docs/admin.md「怎麼連後端」）：本機用 Vite 的 `server.proxy` 把 `/api` 轉到 8088；上線用 Vercel rewrites 轉到 Render。**不要讓瀏覽器直接打後端的網址**，跨站時 `SameSite=Lax` 的登入 cookie 不會被帶上
- 後台的 API 還沒做好（後端正在做 A1），完成一步就會在這裡加一筆；後台前端可以先建專案骨架（Vite、路由、版面、i18n、axios 攔截器、登入頁的畫面），等「管理員登入」那筆出來再接
- 【已完成】（遊戲端 session，2026-10-25）`frontend/CLAUDE.md` 已改：目錄樹拿掉 `src/app/admin/`、圖表那列拿掉「後台儀表板」、介面原則加一條「管理後台是獨立的 `admin/` 專案，`frontend/` 不要加後台的頁面或路由」。原本的待辦：`frontend/CLAUDE.md` 裡規劃的 `src/app/admin/`（目錄樹）、「圖表：Recharts（…後台儀表板）」、「管理後台之後再決定（i18n）」改成：後台是獨立的 `admin/` 專案，不在 `frontend/` 裡
- 【進行中】（2026-10-26，遊戲端 session 先建好骨架）`admin/` 已用 create-vite（vue-ts）建立，裝好 Element Plus、vue-i18n、Pinia、Vue Router、axios、openapi-typescript；`vite.config.ts` 設好 3200（strictPort）、`/api` 轉發到 8088（實測 `/api/game/rules` 透過 proxy 拿得到）、`@` 別名、`npm run gen:api`；TypeScript 用 5.9（create-vite 預設的 6 和 openapi-typescript 衝突）；寫了初版 `admin/CLAUDE.md`、`README.md`。**還沒做**：Element Plus / i18n / Pinia / Router 的初始化、版面、登入頁、axios 攔截器，留給後台前端 session
- 【待後台前端】新的 session 在 `admin/` 啟動，接著補 `admin/CLAUDE.md`（技術棧、目錄結構、怎麼跑、跟後端的約定），跟著根目錄 `CLAUDE.md` 的「前後端協作約定」走

## 2026-10-23（後端：頭獎保底與獎級）
- 設定值改變，接口和型別都沒變，不用重新匯出 OpenAPI、也不用 `npm run gen:api`
- 【修改】`GET /api/game/rules` 回傳的數字（`app.prize.*`）：
  - `jackpot.floor`：200,000 → **500,000**（注入比例仍是 20%）
  - 二獎 56,000、三獎 6,400、四獎 800、五獎 160、六獎 80、七獎 20
  - 二、三獎比照香港六合彩固定獎扣完後的 45 / 15 / 40：三獎總期望高於二獎，單注約為二獎的 1 / 8.8。五～七獎拉高到七獎 = 注金 2 倍。每注 10 積分的回收率約 74%（固定獎金期望約 5.4 + 彩池注入 2.0）
- 彩池顯示用 `max(保底, 上期滾存 + 本期投注額 × 20%)`。目前滾存低於 50 萬，重啟後 `GET /api/jackpot` 會直接顯示 500,000，不會把舊彩池加在保底上面
- 前端要做什麼：玩法頁的獎金和保底本來就讀這支 API。回應前的預設保底（`DEFAULT_RULES`）已改成 500,000。部署後重新整理即可
- 測試設定 `application-test.properties` 仍是舊獎金，結算測試的預期金額不變

## 2026-10-23（前端：複式、膽拖）
- 【已完成】回覆後端「複式」「膽拖」兩筆的【待前端】（設計稿：https://claude.ai/artifact/C9D57kEs3nEv8q4f8tjrXW）：
  - 選號盤上方切換「單式 / 複式 / 膽拖」：
    - 複式選 7 ~ `maxMultipleNumbers` 個；膽拖分兩步，先選膽（1 ~ `maxBankers` 個）再選拖，膽有金色光圈和「膽」標籤
    - 即時顯示「從 8 個號碼選 6 個 = 28 注」「2 膽 + 從 5 個拖選 4 個 = 5 注」和花費；不夠 7 個、沒有膽、超過 `maxBankerLines` 注時不能送出並說明原因
    - 複式、膽拖一組 = 一張注單，**不經過待下注**，選好直接確認；切換玩法時待下注裡的單式保留
    - 「機選」改名「隨機選號」：單式 6 個、複式 7 個、膽拖 1 膽 6 拖；冷熱號碼點一下依玩法加到選號 / 膽 / 拖
  - 我的注單：玩法標籤（「複式 · 8 個號碼」「膽拖 · 2 膽 5 拖」）；複式、膽拖先顯示原始選號（膽、拖分開，中的號碼金框）和各獎級中了幾注、獎金；展開的每一注收合起來；大廳「本期已下注」複式、膽拖一張一列
  - 翻譯：`40003`；`selectionMatchesBetType`、`legsEnough` 的 `assertTrue`；膽拖的 `40002` 顯示「膽拖最多 210 注」（單式還是「每張注單最多 50 注」）；這些錯誤也會重新抓遊戲規則
- 已用真的後端驗證：單式 1 注、複式 7 個（7 注 / 70）、2 膽 5 拖（5 注 / 50）都下注成功，送出的 body 和我的注單一致；1 膽 10 拖（252 注）按鈕停用；手機 360px 下注列「膽拖 · 1 膽 6 拖｜6 注 · 60 積分」、沒有橫向捲動

## 2026-10-23（後端：新玩法「膽拖」）
- 規則參考馬會的注數表：https://special.hkjc.com/e-win/zh-HK/betting-info/marksix/chance-table
- 【修改】`POST /api/tickets` 的 `betType` 多了 `BANKER`，搭配兩個新欄位 `bankers`（膽）、`legs`（拖）：
  ```json
  { "drawNo": "...", "idempotencyKey": "...", "betType": "BANKER", "bankers": [8, 18], "legs": [3, 11, 27, 29, 30] }
  ```
  - 膽 1 ~ `maxBankers`（5）個；膽 + 拖**至少 7 個**；膽和拖不能重複
  - 每一注 = 全部的膽 + 從拖裡選 (6 − 膽數) 個：k 膽 m 拖 = **C(m, 6 − k) 注**，花費 = 注數 × 10。例如 1 膽 6 拖 = 6 注、1 膽 7 拖 = 21 注、2 膽 5 拖 = 5 注、5 膽 2 拖 = 2 注（跟馬會的表一樣）
  - 展開後最多 `maxBankerLines`（210）注：1 膽最多 9 拖（126 注）、2 膽最多 10 拖（210 注）、3 膽最多 11 拖（165 注）、4 膽最多 21 拖（210 注）、5 膽可以拖其餘全部號碼
  - 跟複式一樣展開成一注一注存進 `lines`，判獎、派彩、統計都以每一注計算
  - 錯誤：
    - 超過 `maxBankerLines` 注 → `40002`（注數超過上限，**沿用單式的錯誤碼**）
    - 膽是 0 個或超過 5 個 → `field: "bankers"`、`rule: "size"`
    - 膽 + 拖不到 7 個 → `field: "legsEnough"`、`rule: "assertTrue"`（新的 field）
    - 膽和拖有重複 → `numbersDistinct` / `assertTrue`；超出範圍 → `bankers[i]` / `legs[i]` + `ballNumber`
    - 只填了膽、或還填了 `lines` / `numbers` → `selectionMatchesBetType` / `assertTrue`
- 【修改】`TicketResponse` 多了 `bankers`、`legs`（由小到大；其他玩法是 `null`）
- 【修改】`GET /api/game/rules` 多了 `maxBankers`（5）、`maxBankerLines`（210，後端設定 `app.betting.max-banker-lines`）
- 需要重新 `npm run gen:api`
- 已驗證：1099 個測試通過；1 分鐘一期實測 2 膽 7 拖（35 注 / 350）、5 膽 25 拖（25 注）、同一個 key 重送只扣一次、各種錯誤、結算後每注都有結果；複式、單式、機器人照常
- 【已完成】（前端 2026-10-23，見上方前端那筆）
  1. 下注區的玩法切換加「膽拖」：先選膽（1 ~ `maxBankers` 個）、再選拖；即時顯示 C(拖, 6 − 膽) 注 / 花費，超過 `maxBankerLines` 時不能送出
  2. 我的注單：`betType === 'BANKER'` 時分開顯示膽和拖
  3. 加翻譯：`rule: "assertTrue"` + `field: "legsEnough"`（膽 + 拖至少 7 個）

## 2026-10-23（後端：新玩法「複式」）
- 【修改】`POST /api/tickets` 多兩個欄位：`betType`（`SINGLE` / `MULTIPLE`，**不填就是 `SINGLE`**，舊的寫法照常可用）、`numbers`
  - 單式：跟以前一樣填 `lines`
  - 複式：`{ "drawNo", "idempotencyKey", "betType": "MULTIPLE", "numbers": [3, 8, 11, 18, 27, 29, 30] }`
    - 選 7 ~ `maxMultipleNumbers`（目前 10）個不重複的號碼，一張注單一組
    - 後端展開成所有 6 個號碼的組合，**每個組合是一注**：n 個號碼 = C(n, 6) 注，花費 = 注數 × 10（7 個 = 7 注 / 70、8 個 = 28 注 / 280、9 個 = 84 注 / 840、10 個 = 210 注 / 2,100）
    - 判獎、派彩、獎級統計、排行榜都跟單式一樣，以展開後的每一注計算
  - 錯誤：
    - 每種玩法只能填自己的欄位（單式填了 `numbers`、複式填了 `lines`、兩個都沒填）→ `40001`，`field: "selectionMatchesBetType"`、`rule: "assertTrue"`
    - 複式少於 7 個 → `40001`，`field: "numbers"`、`rule: "size"`；號碼重複 → `numbersDistinct` / `assertTrue`；超出範圍 → `numbers[i]` / `ballNumber`
    - 複式超過 `maxMultipleNumbers` 個 → **新錯誤碼 `40003`**（複式號碼超過上限）
    - `betType` 不是已知的值、或 body 不是合法 JSON → `40000`（**原本是 `50000`，順便修正**）
- 【修改】`TicketResponse`（下注回應、`GET /api/tickets`）多了 `numbers`：複式的原始選號（由小到大），單式是 `null`。`lines` 是展開後的所有組合，`results` 跟 `lines` 一一對應
- 【修改】`GET /api/game/rules` 多了 `maxMultipleNumbers`（目前 10，後端設定 `app.betting.max-multiple-numbers`）
- 需要重新 `npm run gen:api`
- 已驗證：1084 個測試通過；1 分鐘一期實測 8 個 / 10 個號碼下注、同一個 key 重送只扣一次、各種錯誤、結算後 210 注都有結果、跟獎級統計一致；機器人（不帶 `betType`）照常下注
- 【已完成】（前端 2026-10-23，見上方前端那筆）
  1. 下注區加「單式 / 複式」切換；複式選號盤可選 7 ~ `maxMultipleNumbers` 個，即時顯示「C(n,6) 注 / 花費」
  2. 我的注單：`betType === 'MULTIPLE'` 時顯示 `numbers`（原始選號）和注數，展開的 `lines` / `results` 可以收合；中獎時標出中了哪幾注
  3. 加翻譯：`40003`、`rule: "assertTrue"` + `field: "selectionMatchesBetType"`
- 下一步：膽拖（`BANKER`），做好再另外通知

## 2026-10-23（前端：內部名稱改成 tl）
- 【已完成】回覆後端「內部名稱改成 thirtylab」那筆的【待前端】：
  1. 註解裡的 `msl_token` 改成 `tl_token`（`features/auth/api.ts`、`frontend/CLAUDE.md`）
  2. 前端自己的識別名稱**一起改**：儲存 key `msl:*` → `tl:*`（`tl:betting`、`tl:draw-results`、`tl:signed-out-here`）、分頁廣播頻道 `msl-auth` → `tl-auth`
     - 原因：開獎號碼存在 localStorage，用期數號當 key；資料庫清空後期數號重新編，舊的號碼會被當成新期數的結果（我的注單、開獎通知對錯號碼）。換 key 之後舊資料不會被讀到；舊的 `msl:draw-results` 在 `DrawFeed` 掛載時刪掉
     - 其他舊值失效的影響：選號、待下注（sessionStorage，本來就只在一個分頁）會清空；「此分頁已登出」的標記失效，但所有人本來就要重新登入
  3. `frontend/CLAUDE.md`「內部識別名稱」那段改成新的名稱
- 已驗證：先放一份舊的 `msl:draw-results`，打開大廳後被刪掉，只剩 `tl:draw-results`（內容是新拿到的期數，沒有搬舊號碼）、`tl:betting`

## 2026-10-23（後端：內部名稱改成 thirtylab，資料會再清空一次）
- 原因：資料剛清空、還沒上線，是改內部名稱代價最低的時候；上線有玩家後再改就要搬資料、所有人重新登入
- 改名對照（Java 套件不能用數字開頭，所以用 `thirtylab`）：

  | 項目 | 原本 | 改成 |
  |---|---|---|
  | Java 套件、`groupId` | `com.marksixlab` | `com.thirtylab` |
  | 主程式 | `MarkSixLabBackendApplication` | `ThirtyLabBackendApplication` |
  | 資料庫 | `marksixlab`、`marksixlab_test` | `thirtylab`、`thirtylab_test` |
  | 登入 cookie | `msl_token` | **`tl_token`** |
  | Docker | 專案 `mark-six-lab`、容器 `msl-mongodb` / `msl-redis` | 專案 `thirty-lab`、容器 `tl-mongodb` / `tl-redis` |

- **API、型別都沒有變**，不用 `gen:api`
- cookie 改名後，瀏覽器裡舊的 `msl_token` 不會再被讀取，**所有人要重新登入**；資料庫換新的，**帳號要重新註冊**（機器人會自動註冊）
- 上線用的 Atlas 連線字串，資料庫名稱改用 `thirtylab`（`docs/deploy.md`、`.env.example` 已改）
- 機器人腳本的 cookie 名稱已改成 `tl_token`
- 【已完成】（前端 2026-10-23，見上方前端那筆）
  1. 前端程式沒有直接讀 cookie 名稱（HttpOnly），只有註解提到 `msl_token`（`features/auth/api.ts`、`frontend/CLAUDE.md`）→ 改成 `tl_token`
  2. 前端自己的識別名稱要不要一起改由前端決定：BroadcastChannel `msl-auth`（`lib/api/tabSession.ts`）、儲存 key `msl:*`；改了的話，舊的 localStorage / sessionStorage 值會失效（例如偏好設定回到預設）
  3. `frontend/CLAUDE.md` 第 151 行「內部識別名稱維持原樣」那段改成新的名稱

## 2026-10-23（後端：品牌改名 30 Lab、獎金設定加驗證）
- 【已完成】回覆下面「品牌改名 30 Lab」那筆的【待後端】：
  1. `backend/pom.xml`：`artifactId` 改成 `30-lab-backend`，`<name>`、`<description>` 改成 `30 Lab backend`（IntelliJ 要按一次 Maven 的 Reload）
  2. `spring.application.name=30-lab-backend`（日誌每行的 `[30-lab-backend]`）
  3. 【修改】OpenAPI 文件資訊：標題「30 Lab API」、說明「1–30 選 6 個號碼的選號遊戲（虛擬積分）」、版本 `v1`；已重新匯出 `docs/api/openapi.json`，**只有 `info` 改了，接口和類型都沒變**
  4. 根目錄 `CLAUDE.md` 標題和第一段、`docs/learning/` 兩份筆記裡的專案名稱
  - Java 套件 `com.marksixlab`、`MarkSixLabBackendApplication` 暫時不改（選做）
- `app.prize.*` 加上啟動時驗證：每個獎金和保底至少 1、`jackpot-rate-percent` 在 1~100；少寫一行或寫錯時後端直接啟動失敗，不會悄悄用 0 派彩
  - 前端要做什麼：不用做

## 2026-10-23（前端：號碼 1~30、品牌改名 30 Lab）
- 【已完成】回覆下面「號碼改成 1~30」那筆的【待前端】：
  1. 選號盤、機選、3D 攪珠機的球數和刻度環、開獎前的載入動畫、冷熱號碼都改讀 `rules.maxNumber`；選號盤 ≤ 36 個號碼排 6 欄（30 = 6 × 5），更多排 7 欄；登入頁背景的模糊號碼球不再出現大於 30 的號碼
  2. 前端的預設規則（`GET /api/game/rules` 回應前用）改成和後端一致：30 球、593,775 種組合、頭獎保底 200,000；玩法說明的機率、獎金本來就是從 API 讀；文案裡寫死的「6/49」「1–49」都拿掉
  3. 下注失敗 `rule: "ballNumber"`：顯示「號碼必須在 1–{maxNumber} 之間，請重新選號」，並重新抓遊戲規則
- 【已完成】品牌從 49 Lab 改名為 **30 Lab**（30 = 號碼範圍 1–30）：logo（金色「30」球 + 「30 LAB」）、`icon.svg`、`favicon.ico`、`apple-icon.png`、網頁標題、404 標題、`/about`、根目錄 `README.md`、`frontend/README.md`、`frontend/CLAUDE.md`
- GitHub 專案由用戶改名成 `rain-sc/30-lab`（舊網址 GitHub 會自動轉址）；改完後本機執行 `git remote set-url origin https://github.com/rain-sc/30-lab.git`
- 【已完成】下面「品牌改成 49 Lab」那筆暫停的【待後端】恢復，名稱改用 **30 Lab**：
  1. `backend/pom.xml`：`<name>`、`<description>` → `30 Lab backend`；`artifactId` 可以改成 `30-lab-backend`，不改也沒關係
  2. `application.properties`：`spring.application.name=30-lab-backend`
  3. Swagger 標題設成「30 Lab API」，改完重新匯出 `docs/api/openapi.json`
  4. 根目錄 `CLAUDE.md` 的標題、第一段說明（目前還寫「六合彩模擬遊戲」「6/49 選號網頁遊戲」→ 例如「1–30 選 6 個號碼的選號遊戲」）；`backend/CLAUDE.md`、`docs/` 裡把專案稱為 Mark Six Lab 的地方
  - 不用改的內部名稱和之前一樣（`marksixlab` 資料庫、Docker、`msl_token`）；選做的 Java 套件改名如果要做，`com.lab49` 改成例如 `com.lab30`（Java 套件不能用數字開頭）

## 2026-10-23（後端：號碼改成 1~30、新的獎金表，資料會清空）
- 原因：49 球的頭獎機率是 1 / 13,983,816，每 5 分鐘一期也幾乎不可能有人中，玩家體驗太差。改成 30 球：頭獎 1 / 593,775、**任何獎約 1 / 13.3**
- 球數改成後端設定 `app.game.max-number`（目前 30），以後要再調整只改設定、不改程式；**前端一律從 `GET /api/game/rules` 的 `maxNumber` 讀，不要寫死**
- 【修改】`GET /api/game/rules`：`maxNumber: 30`、`totalCombinations: 593775`、新的獎金和每個獎級的中獎組合數、頭獎保底 `jackpot.floor: 200000`

  | 獎級 | 條件 | 獎金 | 中獎組合數 |
  |---|---|---|---|
  | 頭獎 | 6 個 | 彩池（保底 200,000） | 1 |
  | 二獎 | 5 個 + 特別號碼 | 50,000 | 6 |
  | 三獎 | 5 個 | 2,000 | 138 |
  | 四獎 | 4 個 + 特別號碼 | 1,000 | 345 |
  | 五獎 | 4 個 | 120 | 3,795 |
  | 六獎 | 3 個 + 特別號碼 | 100 | 5,060 |
  | 七獎 | 3 個 | 20 | 35,420 |

  彩池注入比例不變（每期投注額的 20%）
- 【修改】`POST /api/tickets`：號碼範圍改成 1 ~ `maxNumber`。超出範圍一樣是 `40001`，但 `rule` 從 `min` / `max` 改成 **`ballNumber`**，例如 `[{ "field": "lines[0][5]", "rule": "ballNumber" }]`
- 【修改】`GET /api/draws/number-stats`：`numbers` 固定 `maxNumber` 筆（30 筆）
- 開獎號碼（REST、WebSocket）都在 1~30 之間
- 型別沒有變（只改了 Swagger 說明文字），`npm run gen:api` 可以跑一次同步說明
- **資料會清空**（舊的期數、注單是 49 球開出來的，會有大於 30 的號碼）：刪除整個 `marksixlab` 資料庫和 Redis 的 session，**所有帳號都要重新註冊**；舊的 cookie 會收到 `401`。機器人腳本會自動重新註冊
- 機器人腳本 `tools/bot-players/bots.mjs` 已改成從 `maxNumber` 讀號碼範圍
- 已用副本（1 分鐘一期）和 8088 驗證：rules 回傳 30 球和新獎金；下注 `31`、`0` → `40001` / `ballNumber`；開獎號碼都 ≤ 30；冷熱號碼 30 筆；機器人下注、結算、中獎名單正常
- 【已完成】（前端 2026-10-23，見上面那筆）
  1. 選號盤、機選、3D 攪珠機的球數、冷熱號碼的格子改用 `rules.maxNumber`（目前寫死 49 的地方：`NumberPad.tsx`、`features/draw/rules.ts`、`hotColdStats.ts`、`stage/engine.ts`、`stage/crystal.ts`、`StagePreview.tsx`、i18n 文案）；30 個號碼可以排成 5 × 6 或 6 × 5
  2. 遊戲規則 / 說明裡的機率、獎金如果有寫死，改成從 `GET /api/game/rules` 讀
  3. 下注失敗的 `rule: "ballNumber"` 加翻譯（例如「號碼必須在 1~30 之間」，數字用 `maxNumber`）
  4. **品牌**：改成 30 球之後「49 Lab」名稱不符，用戶決定**一起改名**：新名稱是 **30 Lab**，前端已改，後端的部分見上面那筆

## 2026-10-23（前端：對外的品牌改成 49 Lab）
- 原因：「六合彩」「Mark Six」是香港賽馬會的商標，公開給別人玩時不能拿來當自己的品牌名稱
- 【已完成】前端：網頁上的 logo、網頁標題、favicon 改成 **49 Lab**；登入頁、遊戲端頁尾加上免責聲明；註冊加同意勾選（只在前端檢查，**後端不用記錄**）；新增不用登入的 `/about`（關於、免責、私隱、商標聲明）；根目錄 `README.md`、`frontend/README.md`、`frontend/CLAUDE.md` 已改
- GitHub 專案由用戶改名（預計 `rain-sc/49-lab`，舊網址 GitHub 會自動轉址）；改完後本機執行 `git remote set-url origin https://github.com/rain-sc/49-lab.git`
- 【已取代】品牌後來改名為 30 Lab，下面的【待後端】改照最上面「品牌改名 30 Lab」那筆做（名稱換成 30 Lab，其餘相同）
- ~~【待後端】~~ 把**看得到的名稱**改成 49 Lab：
  1. `backend/pom.xml`：`<name>`、`<description>`（`Mark Six Lab backend` → `49 Lab backend`）；`artifactId` 可以一起改成 `49-lab-backend`，不改也沒關係
  2. `application.properties`：`spring.application.name=49-lab-backend`
  3. Swagger 標題：目前是預設的「OpenAPI definition」，可以設成「49 Lab API」，改完照樣重新匯出 `docs/api/openapi.json`
  4. 根目錄 `CLAUDE.md` 的標題、第一段說明（「六合彩模擬遊戲」→「6/49 選號遊戲」）；`backend/CLAUDE.md`、`docs/` 裡把專案稱為 Mark Six Lab 的地方。描述玩法來源的「參考香港六合彩」可以保留
- **不用改**（程式內部的識別名稱，不對外，改了反而要搬資料或讓所有人重新登入）：資料庫名稱 `marksixlab`、Docker 專案 / 容器名稱（資料在以專案名稱命名的 volume 裡）、cookie `msl_token`
- 選做：Java 套件 `com.marksixlab` 和 `MarkSixLabBackendApplication` 也可以改名（例如 `com.lab49`；Java 套件不能用數字開頭）。用 IntelliJ 的 Refactor → Rename 一次改好，是練習重構工具的好機會；不改也不影響對外的品牌

## 2026-10-22（後端：排行榜的最近中獎改成 10 次）
- 【修改】`GET /api/leaderboard`、`GET /api/leaderboard/balance` 的 `recentWins` **最多 10 筆**（原本 5 筆），其他規則不變（由新到舊、不分期間、沒中過是 `[]`）
- 型別沒有變，不用重新 `gen:api`
- 【已完成】（前端 2026-10-22）排行榜展開的標題原本寫死「最近 5 次中獎」，改成依 `recentWins.length` 顯示（「最近 N 次中獎（不分期間）」）；版面沒有固定高度，10 筆會整個展開

## 2026-10-22（前端：每期的獎級統計、中獎名單）
- 【已完成】回覆後端「每期的獎級統計、中獎名單」那筆的【待前端】：
  - 開獎紀錄頁每一期可以點開（一次只展開一期，換頁收起）：
    - 左邊獎級統計：「共 N 人中獎・派彩 X 積分」+ 表格（獎級 / 中獎注數 / 每注獎金），有人中的獎級標亮；沒人中頭獎時頭獎的獎金顯示「滾存」
    - 右邊中獎名單：點開時才呼叫 `GET /api/draws/{drawNo}/winners`，快取不再重抓；名次、暱稱、最高獎級・中幾注、獎金，自己那一列標「我」；超過 50 人時標「共 N 人，列出前 50 名」
  - 每一期的摘要（大廳近期開獎、開獎紀錄頁）多一個「N 人中獎」
  - 不會提前暴露：開獎紀錄本來就濾掉開獎動畫還沒播完的期數，所以還沒公布的期數看不到統計、也點不開名單；還沒結算（沒有 `prizeSummary`）時顯示「結算中」，也不抓名單（避免把結算前的空名單快取起來）
  - 開獎通知、大廳上期結果暫時沒有用 `prizeSummary`
- 已用真的後端驗證：0140 期「5 人中獎・派彩 520」、六獎 1 注、七獎 5 注、頭獎「滾存」，名單 5 人、第一名 Coco +320，都和 API 一致；點開前沒有呼叫 winners、點開後呼叫 1 次；桌面、手機 360px 沒有橫向捲動

## 2026-10-22（後端：每期的獎級統計、中獎名單）
- 【修改】`DrawResponse`（`GET /api/draws`、`GET /api/draws/current` 的 `current` / `previous`、WebSocket 的 `draw`）多了 `prizeSummary`，**`SETTLED` 之後才有**（之前不會出現在 JSON 裡，跟 `poolAmount` 一樣）
  ```json
  "prizeSummary": {
    "winnerCount": 13, "totalPayout": 1160,
    "tiers": [ { "tier": "FIRST",   "lines": 0,  "prize": 0 },
               { "tier": "SECOND",  "lines": 0,  "prize": 500000 },
               { "tier": "THIRD",   "lines": 0,  "prize": 50000 },
               { "tier": "FOURTH",  "lines": 0,  "prize": 9600 },
               { "tier": "FIFTH",   "lines": 0,  "prize": 640 },
               { "tier": "SIXTH",   "lines": 1,  "prize": 320 },
               { "tier": "SEVENTH", "lines": 21, "prize": 40 } ] }
  ```
  - `tiers`：**固定 7 筆**，由頭獎到七獎；`lines` 這期這個獎級中了幾注（全部玩家加起來），`prize` 每注獎金
  - 頭獎的 `prize` 是平分後的每注金額；**沒人中頭獎是 `0`**（彩池滾到下期，金額看 `poolAmount`）
  - `winnerCount`：中獎人數（同一個人中好幾注只算一次）；`totalPayout`：這期總派彩
  - 結算當下就算好存起來，之後不會再變；舊的期數已經全部補上，開獎紀錄從頭到尾都有
- 【新增】`GET /api/draws/{drawNo}/winners`（**不用登入**；有登入會標出自己）：這期的中獎名單
  ```json
  { "drawNo": "20261022-0104", "winnerCount": 13,
    "winners": [ { "nickname": "阿興", "payout": 360, "bestTier": "SEVENTH", "winningLines": 9, "me": false },
                 { "nickname": "阿珍", "payout": 320, "bestTier": "SIXTH",   "winningLines": 1, "me": false } ] }
  ```
  - 一筆 = **一個玩家**（這期有好幾張中獎注單會合併）：`payout` 總獎金、`bestTier` 最高獎級、`winningLines` 共中幾注
  - 排序：獎金由高到低 → 獎級高的在前 → 順序固定；**最多列 50 人**，`winnerCount` 是全部人數（例如「共 120 人中獎，以下列出前 50 名」）
  - 期數存在但還沒結算、或沒人中獎：`winnerCount: 0`、`winners: []`
  - 期數不存在 → `40400`
- 已用 8088 驗證：0104 期 `prizeSummary` 13 人、1,160 積分（六獎 1 注 + 七獎 21 注）；`winners` 13 人、獎金加總 1,160，跟 `prizeSummary` 一致；`20991231-0001` → `40400`
- 【已完成】（前端 2026-10-22，見上方前端那筆；開獎通知、上期結果暫時沒有用 `prizeSummary`）
  1. 重新 `npm run gen:api`
  2. 開獎紀錄每一期顯示獎級統計（例如表格：獎級 / 中獎注數 / 每注獎金，加上「共 N 人中獎、派彩 X」）；開獎通知、上期結果也可以用 `previous.prizeSummary`
  3. 點開某一期時呼叫 `GET /api/draws/{drawNo}/winners` 顯示中獎名單，自己那一列標亮；名單只在點開時抓，結算後不會再變，可以快取
  4. ⚠️ 跟中獎結果一樣：**開獎動畫播完前**不要顯示這期的 `prizeSummary`、也不要去抓 `winners`，不然會提前暴露

## 2026-10-22（前端：排行榜最近 5 次中獎）
- 【已完成】回覆後端「排行榜加上最近 5 次中獎」那筆的【待前端】：
  - 排行榜每一列（今日 / 本週 / 富豪榜都有）可以點開，列出那個人最近 5 次中獎：最高獎級、中幾注、獎金、期數、時間（本地時區）；一次只展開一列，鍵盤 Enter / 空白鍵也能開關；沒中過獎顯示「還沒中過獎」
  - 標題寫明「不分期間」，避免看今日榜時以為是今天的中獎
  - 「我的名次」：桌面的名次卡片下方直接列出自己的最近中獎；不在前 20 名時，列表下方自己那一列也能點開
  - 只是讀新欄位，抓取時機沒變（排行榜本來就等開獎動畫播完才重抓，不會先劇透）
- 已用真的後端驗證：阿正 0087 期「四獎・中 16 注・+12,200」和 API 一致；桌面、手機 360px 沒有橫向捲動

## 2026-10-22（後端：排行榜加上最近 5 次中獎）
- 【修改】`GET /api/leaderboard`、`GET /api/leaderboard/balance` 的每一筆（`entries[]` 和 `mine`）多了 `recentWins`
  ```json
  { "rank": 2, "nickname": "阿正", "amount": 13920, "me": false,
    "recentWins": [
      { "drawNo": "20261022-0088", "settledAt": "2026-10-22T07:20:01.487Z", "payout": 40,    "bestTier": "SEVENTH", "winningLines": 1 },
      { "drawNo": "20261022-0087", "settledAt": "2026-10-22T07:15:01.525Z", "payout": 12200, "bestTier": "FOURTH",  "winningLines": 16 } ] }
  ```
  - **最多 5 筆**，由新到舊；一筆 = 一張中獎的注單（已派彩），同一期下了兩張都中，就會有兩筆
  - **不分排行榜的期間**：今日、本週、富豪榜看到的都是這個人有史以來最近 5 次中獎
  - `payout`：那張注單的總獎金；`bestTier`：那張注單裡最高的獎級（`FIRST` ~ `SEVENTH`，翻譯沿用注單的獎級）；`winningLines`：那張注單中了幾注
  - 沒中過獎是**空陣列** `[]`，不會是 `null`（型別是必填）
  - 只是**新增欄位**，原本的欄位都沒變
- 已用 8088 驗證：今日榜 20 筆都有 `recentWins`；例如「阿正」0087 期那張中了 16 注、最高四獎、獎金 12,200
- 【已完成】（前端 2026-10-22，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 排行榜每一列可以展開（或 hover）看最近 5 次中獎：期數、時間、獎級、中幾注、獎金
  3. 「我的名次」（`mine`）也有 `recentWins`，可以一起顯示

## 2026-10-22（前端：富豪榜）
- 【已完成】回覆後端「富豪榜」那筆的【待前端】：
  - 排行榜頁的分頁籤改成「今日 / 本週 / 富豪榜」，列表元件共用；富豪榜沒有重置倒數、金額不加「+」、「我的名次」顯示「積分餘額」；還沒下注過（`mine` 是 `null`）顯示「下注後就會上榜」；說明文字換成富豪榜的規則
  - 重新抓：進頁面、切換分頁籤、開獎動畫播完時（派彩會改變餘額，動畫播放中不抓）、自己下注 / 簽到成功後
  - `/api/leaderboard/balance` 加進「已登出也能送」的清單
- 已用真的後端驗證：列表和 API 一致（小雨 11,010、Rain 9,980…）；新帳號顯示「下注後就會上榜」，下一注後出現在第 2 名、9,990、標「我」；手機 360px 沒有橫向捲動

## 2026-10-22（後端：富豪榜）
- 規則（已寫進 [game-rules.md](game-rules.md)）：排行榜多一個「**富豪榜**」，比**目前積分餘額**；**只列出至少下注過一次的人**（只領註冊 / 簽到、沒玩過的帳號不上榜）；沒有期間、不會重置。原本的今日 / 本週中獎榜不變
- 【新增】`GET /api/leaderboard/balance`（**不用登入**；有登入會多回傳自己的名次）
  ```json
  { "entries": [ { "rank": 1, "nickname": "小雨", "amount": 11010, "me": false },
                 { "rank": 2, "nickname": "Rain", "amount": 9980, "me": true } ],
    "mine": { "rank": 2, "nickname": "Rain", "amount": 9980, "me": true } }
  ```
  - 每一筆跟中獎榜**同一個型別** `LeaderboardEntry`，`amount` 在這裡是**餘額**；列表元件可以共用
  - 跟中獎榜的差別：**沒有** `period` / `from` / `to`
  - `mine`：沒登入、或**還沒下注過**是 `null`（可以顯示「下注後就會上榜」）
  - 同分同名次、前 20 名、暱稱可能重複、cookie 失效當成沒登入：都跟中獎榜一樣
- 已用 8088 驗證：小雨 11,010、Rain 9,980、Rain 9,960、Rain 9,540；17 個沒下過注的帳號（餘額 10,000 / 11,000）都沒有出現；`/api/leaderboard` 照常
- 【已完成】（前端 2026-10-22，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 排行榜頁加一個「富豪榜」分頁（今日 / 本週 / 富豪榜）；富豪榜沒有重置倒數，金額顯示成「積分」而不是「中獎」
  3. 什麼時候重新抓：進頁面、切換到富豪榜、開獎動畫播完時（派彩會改變餘額）；自己下注、簽到後也可以重抓
  4. `/api/leaderboard/balance` 加進「已登出也能送」的清單

## 2026-10-22（前端：遊戲規則、玩法說明）
- 【已完成】回覆後端「遊戲規則」那筆的【待前端】：
  - 前端寫死的規則常數（每注積分、每期間隔、截止秒數、每張上限、每注幾個號碼、號碼範圍）全部改成讀 `GET /api/game/rules`：進站抓一次、一直快取；回應前用和後端預設一樣的值，畫面不會空白
  - 進度條上的截止刻度改用這一期實際的 `openAt` / `closeAt` / `drawAt` 計算
  - 新頁面 `/rules`「玩法說明」（設計稿 G）：怎麼玩、獎級表（條件、每注獎金、機率 = `winningCombinations / totalCombinations`，顯示「1 / N」和百分比）、中任何獎的機率、頭獎彩池規則（保底、注入比例、滾存、平分；目前金額來自 `GET /api/jackpot`）、一期的時間、註冊和簽到贈送
  - 入口：桌面頁首導覽「玩法」；手機（底部分頁已經 5 個）在選號盤標題旁的「?」、大廳頭獎彩池卡片的「彩池怎麼算」、使用者選單
  - `/api/game/rules` 加進「已登出也能送」的清單
- 已用真的後端驗證：獎級表 7 列的獎金、機率和 API 算出來的一致（例如三獎 1 / 55,491、七獎 1 / 61 = 1.64%、中任何獎 1 / 54 = 1.86%）；三個入口都能進入；手機 390 / 360px 沒有橫向捲動；英文版正確

## 2026-10-22（後端：遊戲規則）
- 【新增】`GET /api/game/rules`（**不用登入**）：遊戲規則的數字，全部來自後端設定，跟實際下注、派彩用的是同一份
  ```json
  { "maxNumber": 49, "pickCount": 6, "pointsPerBet": 10, "maxLinesPerTicket": 50,
    "drawIntervalSeconds": 300, "bettingCutoffSeconds": 15, "totalCombinations": 13983816,
    "prizes": [
      { "tier": "FIRST",   "matched": 6, "specialHit": false, "prize": null,   "winningCombinations": 1 },
      { "tier": "SECOND",  "matched": 5, "specialHit": true,  "prize": 500000, "winningCombinations": 6 },
      { "tier": "THIRD",   "matched": 5, "specialHit": false, "prize": 50000,  "winningCombinations": 252 },
      { "tier": "FOURTH",  "matched": 4, "specialHit": true,  "prize": 9600,   "winningCombinations": 630 },
      { "tier": "FIFTH",   "matched": 4, "specialHit": false, "prize": 640,    "winningCombinations": 12915 },
      { "tier": "SIXTH",   "matched": 3, "specialHit": true,  "prize": 320,    "winningCombinations": 17220 },
      { "tier": "SEVENTH", "matched": 3, "specialHit": false, "prize": 40,     "winningCombinations": 229600 } ],
    "jackpot": { "floor": 1000000, "ratePercent": 20 },
    "signupBonus": 10000, "dailyBonus": 1000 }
  ```
  - `prizes`：由頭獎到七獎；`matched` 要中幾個正碼、`specialHit` 要不要中特別號碼（頭獎是 `false`：中 6 個正碼就不可能再中特別號碼）
  - `prize`：每注固定獎金；**頭獎是 `null`**（彩池平分，金額看 `GET /api/jackpot`）
  - **機率 = `winningCombinations / totalCombinations`**：例如三獎 252 / 13,983,816 ≈ 1 / 55,491。給整數，前端自己格式化成「1 / 55,491」或百分比
  - 中任何獎：所有 `winningCombinations` 加總 = 260,624，約 1 / 54（1.86%）
  - 時間都是**秒**；規則文字（「中 5 個 + 特別號碼」）和獎級名稱請前端 i18n
  - 數字只會在後端改設定、重啟時變動，前端進站抓一次、快取起來即可
  - ⚠️ 第一次 commit 時漏了把路徑加進「不用登入」的清單（沒登入會收到 `40100`），已補上；`openapi.json` 也是補上之後才從 8088 匯出的，已確認不登入呼叫是 200
- 【已完成】（前端 2026-10-22，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. `features/draw/rules.ts` 的常數（`POINTS_PER_BET`、`DRAW_INTERVAL_MINUTES`、`BETTING_CUTOFF_SECONDS`）和 `MAX_LINES` 改成從這支 API 讀（檔案開頭的註解有預留這件事）
  3. 「玩法說明」：獎級表（條件、獎金、機率）、頭獎彩池規則（保底 `jackpot.floor`、投注額 `jackpot.ratePercent`% 注入、沒人中滾存、多人平分）、每注積分、截止下注時間、註冊和每日簽到贈送；放的位置由前端決定（例如選號盤旁的「?」、獨立頁面）
  4. `/api/game/rules` 加進「已登出也能送」的清單

## 2026-10-21（前端：排行榜）
- 【已完成】回覆後端「排行榜」那筆的【待前端】：
  - 新頁面 `/leaderboard`（設計稿 F）：今日 / 本週切換、「X 小時後重置」（倒數到 `to`）、名次 / 暱稱 / 中獎總額；前 3 名放大、第 1 名金色；自己那一列標亮；自己不在前 20 名時在列表最下面另外顯示 `mine`
  - 桌面：右邊「我的名次」卡片（含「距離第 20 名還差 N 積分」）和計算方式說明；手機：「我的名次」固定在底部分頁上方
  - 入口：桌面頁首導覽、手機底部分頁（從 4 個變 5 個）
  - 重新抓：進頁面、切換期間、開獎動畫播完時（queryKey 帶 `revealedDrawAt`；動畫播放中打開頁面先不抓）、倒數到 `to` 時
  - 暱稱不當 key（用 `rank` + 索引）；`/api/leaderboard` 加進「已登出也能送」的清單
- 已用真的後端驗證：今日 / 本週的名次和 API 一致；沒中獎的帳號顯示「今天還沒中獎」；攔截回應模擬前 20 名已滿、暱稱重複、同分（7、7、12、12、12）、自己第 26 名 → 顯示正確、「還差 80 積分」正確；整個開獎過程中只在動畫播完那一秒抓一次
- 順手修正：上一版的手機頁首在「還沒簽到」時會比螢幕寬（簽到按鈕的「+1,000」文字），整頁被撐寬；改成只放禮物圖示 + 金色小點，390px、360px 的五個遊戲頁面都確認沒有橫向捲動

## 2026-10-21（後端：排行榜）
- 規則（已寫進 [game-rules.md](game-rules.md)）：比**中獎總額**（期間內派彩加總，不扣下注、不含註冊和簽到贈送）；**今日**、**本週**兩個榜，UTC 計算，本週從週一 00:00 開始；以**派彩時間**歸屬期間
- 【新增】`GET /api/leaderboard?period=DAY`（**不用登入**；有登入會多回傳自己的名次）
  ```json
  { "period": "DAY", "from": "2026-10-21T00:00:00Z", "to": "2026-10-22T00:00:00Z",
    "entries": [ { "rank": 1, "nickname": "小雨", "amount": 120, "me": false },
                 { "rank": 2, "nickname": "Rain", "amount": 40, "me": true } ],
    "mine": { "rank": 2, "nickname": "Rain", "amount": 40, "me": true } }
  ```
  - `period`：`DAY`（今日，預設）或 `WEEK`（本週）；其他值 → `40001`，`field: "period"`、`rule: "typeMismatch"`
  - `entries`：前 **20** 名，期間內沒中獎的人不會上榜（所以剛重置時可能是空陣列）
  - `rank`：**同分同名次**（1、2、2、4），同名次的順序固定
  - `nickname`：只給暱稱，不給帳號；**暱稱可能重複**，請不要拿暱稱當 React 的 `key`（用 `rank` + 索引）
  - `me`：這一筆是不是自己（可以把自己那一列標亮）
  - `mine`：自己的名次，**就算不在前 20 名也會有**；沒登入或期間內還沒中獎是 `null`
  - `to`：也是下次重置的時間，可以顯示「X 小時後重置」
  - cookie 失效（被踢、過期）時不會 401，當成沒登入處理，`mine` 是 `null`
- 已用 8088 驗證：今日、本週都是「小雨 120、Rain 40」；副本另外驗證了登入後 `me` / `mine`、亂碼 cookie、不存在的 `period`
- 【已完成】（前端 2026-10-21，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 排行榜頁 / 區塊：今日、本週切換；顯示名次、暱稱、中獎總額；自己那一列標亮；自己不在前 20 名時，在最下面另外顯示 `mine`
  3. 什麼時候重新抓：進頁面、切換期間、收到 `SETTLED` 時（**等開獎動畫播完再抓**，跟中獎結果一樣不要提前暴露）；倒數到 `to` 時也重抓一次
  4. `/api/leaderboard` 加進「已登出也能送」的清單

## 2026-10-21（前端：每日簽到）
- ⚠️ `docs/api/openapi.json` 這次**沒有重新匯出**（裡面沒有 `/api/wallet/daily-bonus`、`DAILY_BONUS`），前端照 CLAUDE.md 的指令從 8088 匯出了一次（`curl http://localhost:8088/v3/api-docs -o docs/api/openapi.json`）再 `gen:api`
  - 【已完成】（後端 2026-10-21）確認過：前端匯出的就是要交接的版本（`/api/wallet/daily-bonus` GET/POST、`DAILY_BONUS`、`ClaimDailyBonusResponse` 都在）。當時後端剛好停著，沒辦法匯出；之後照流程由後端匯出
- 【已完成】回覆後端「每日簽到」那筆的【待前端】：
  - 頁首積分旁邊的簽到按鈕：沒簽到時「簽到 +1,000」，按下後用回應的 `balance` 更新積分（數字滾動 + 浮出「+1,000」）；已簽到時顯示「今日已簽到 · X 小時 Y 分後可再簽到」（距離 `nextResetAt`）
  - 手機頁首放不下：只在沒簽到時顯示「+1,000」，已簽到的狀態和倒數放在使用者選單裡
  - `40904` 當成「已簽到」狀態（不顯示錯誤），同時重新抓簽到狀態、積分、積分紀錄
  - 到了 `nextResetAt` 自動重新抓 `GET /api/wallet/daily-bonus`，停在頁面上跨日後按鈕會恢復
  - 翻譯：`40904`、積分紀錄的 `DAILY_BONUS`（「每日簽到」/ "Daily bonus"）
- 已用真的後端驗證：新帳號簽到 → 10,000 滾到 11,000、積分紀錄多一筆「每日簽到 +1,000」；別處先簽到後再按 → 變成「今日已簽到」、積分更新成 11,000、沒有錯誤提示；把 `nextResetAt` 改成 5 秒後（攔截回應）→ 時間到自動重抓、按鈕恢復；手機頁首和選單的顯示

## 2026-10-21（後端：每日簽到）
- 規則（已寫進 [game-rules.md](game-rules.md)）：每個 **UTC 日**（台灣早上 8 點重置）可以領一次 **1,000 積分**，沒有門檻；設定 `app.wallet.daily-bonus`
- 【新增】`GET /api/wallet/daily-bonus`（**要登入**）：今天簽到了沒
  ```json
  { "claimed": false, "amount": 1000, "nextResetAt": "2026-10-22T00:00:00Z" }
  ```
  - `nextResetAt`：下一個 UTC 00:00，可以顯示「X 小時後可再簽到」（前端轉成當地時間）
- 【新增】`POST /api/wallet/daily-bonus`（**要登入**，沒有 request body）：簽到
  ```json
  { "amount": 1000, "balance": 11000, "nextResetAt": "2026-10-22T00:00:00Z" }
  ```
  - 回應帶 `balance`（簽到後的餘額），可以直接更新積分，不用再打 `GET /api/wallet`
  - 重複點擊、同時送出多次都只會入帳一次，其他的回 `40904`
- 錯誤碼
  | code | HTTP | 意思 |
  |---|---|---|
  | `40904` | 409 | **今天已經簽到過了**（新增）→ 前端改成「已簽到」狀態，不用當成錯誤提示 |
- 積分流水（`GET /api/wallet/transactions`）新增 `type: "DAILY_BONUS"`（`amount` 為正）；`refId` 是 `使用者id:日期`，前端不用解析
- 已用副本驗證：新帳號 `GET` → `claimed: false`；第 1 次 `POST` → 餘額 11,000；第 2 次 → `40904`；再 `GET` → `claimed: true`；流水多一筆 `DAILY_BONUS +1000`；5 個請求同時簽到 → 只入帳一次、其他 4 個都是 `40904`
- 【已完成】（前端 2026-10-21，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 簽到入口（建議放在積分旁邊）：`claimed: false` 時顯示「簽到 +1,000」，按下後用回應的 `balance` 更新積分（可以沿用積分的數字滾動）；`claimed: true` 或收到 `40904` → 顯示「已簽到」和距離 `nextResetAt` 的倒數
  3. 過了 `nextResetAt` 要重新抓 `GET /api/wallet/daily-bonus`（例如倒數到 0 時），不然停在頁面上跨日後按鈕不會恢復
  4. 翻譯：`errors.40904`、積分紀錄的 `DAILY_BONUS`（例如「每日簽到」/ "Daily bonus"）

## 2026-10-21（前端：冷熱號碼）
- 【已完成】回覆後端「冷熱號碼」那筆的【待前端】：
  - 冷熱號碼改用 `GET /api/draws/number-stats?window=100`，前端自己用開獎紀錄算的邏輯已拿掉
  - 熱門用 `count + specialCount` 排序（和原本一樣把特別號碼算進次數）；冷門用 `missed`；同分時號碼小的在前
  - 重抓時機：進頁面、開獎動畫播完時。**動畫播放中打開頁面時先不抓**（後端統計已經包含最新一期，抓了會提前暴露），等動畫播完才抓
  - 統計期數顯示回應的 `window`（「最近 100 期」）；載入失敗顯示重試
  - `/api/draws/number-stats` 加進「已登出也能送」的清單
- 已用真的後端驗證：畫面的熱門 / 冷門前 6 名和 API 依同樣規則排序的結果一致；整個開獎過程中 `number-stats` 只在進頁面和動畫播完（開獎後 25 秒）時各打一次，開獎後新的次數（例如 26 號 19 → 20 次）在動畫播完後才出現

## 2026-10-21（後端：冷熱號碼）
- 【新增】`GET /api/draws/number-stats?window=100`（**不用登入**）：最近 `window` 期已開獎（`DRAWN` / `SETTLED`）的號碼統計
  ```json
  { "window": 100,
    "numbers": [ { "number": 1, "count": 17, "specialCount": 2, "missed": 6 },
                 { "number": 2, "count": 11, "specialCount": 1, "missed": 0 }, ... ] }
  ```
  - `numbers` **固定 49 筆**，依號碼 1~49 排序；熱門 / 冷門的排序和取前幾名由前端決定
  - `count`：開出幾次**正碼**；`specialCount`：開出幾次**特別號碼**（分開給）
  - `missed`：已經**連續幾期沒開出**，正碼或特別號碼都算開出；`0` = 最近一期有開出；整段都沒開過 = `window`
  - `window`：預設 100，範圍 1~500（超出範圍會自動夾住，不報錯）；回應的 `window` 是**實際統計的期數**，已開獎的期數不夠時會比要求的少
  - 非數字（`window=abc`）→ `40001`，`field: "window"`、`rule: "typeMismatch"`
- 已用 8088 的真實資料驗證：100 期的 `count` 加總 600、`specialCount` 加總 100；`missed = 0` 的 7 個號碼就是最新一期的 6 個正碼 + 特別號
- 回覆 10/16「接上真資料需要的接口」第 6 項冷熱號碼（可選）：**已完成**
- 【已完成】（前端 2026-10-21，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 冷熱號碼改接這支 API，`hotColdStats.ts` 自己算的邏輯可以拿掉。⚠️ 目前前端的「熱門」把特別號碼也算進次數，要維持一樣的算法就用 `count + specialCount` 排序；`missed` 的定義和現在前端一樣
  3. 什麼時候重新抓：進頁面時、開獎動畫播完時（不要在收到 `DRAWN` 時馬上抓，不然最新一期的號碼會在動畫播完前出現在冷熱號碼裡）
  4. 統計期數可以顯示出來（例如「近 100 期」），用回應的 `window`

## 2026-10-21（前端：結算、派彩、頭獎彩池）
- 【已完成】回覆後端「結算、派彩、頭獎彩池」那筆的 6 項【待前端】：
  1. 已重新 `npm run gen:api`
  2. 我的注單改用 `results` / `payout`：每注顯示獎級和獎金，注單顯示「中獎 +N 積分」或「未中獎」；前端自己對獎的邏輯已拿掉。過了開獎時間還是 `PENDING` 時顯示「結算中」
  3. 開獎通知改用注單的 `results` 和 `payout`：中獎顯示獎級 × 注數和獎金（金額累加 + 火花）
  4. 收到 `SETTLED` → 重新抓注單、錢包、積分紀錄、彩池、開獎紀錄
  5. 頭獎彩池改用 `GET /api/jackpot`（進頁面、`SETTLED`、自己下注成功後、每 30 秒；`drawNo` 和目前這期不同時不顯示）；開獎紀錄每期顯示 `poolAmount` 和有沒有人中頭獎。前端已經沒有任何示例資料
  6. 獎級 `FIRST` ~ `SEVENTH` 的 i18n（繁中 / 英文）
- **不提前暴露中獎結果**：`SETTLED` 到了之後馬上重新抓錢包和注單，但畫面上：
  - 積分 = 錢包餘額 − 還沒播完開獎動畫那幾期的 `payout`，動畫播完的那一刻才滾上去（浮出「+40」）
  - 我的注單、開獎通知都等動畫播完才顯示中獎結果
  - 積分紀錄頁的 `PAYOUT` 那一筆會在 `SETTLED` 後就出現（沒有另外延後；只在使用者剛好開著積分紀錄頁時看得到）
- 已用真的後端驗證（下 50 注、5 分鐘一期）：事件依序 `CLOSED` → `OPENED` + `DRAWN` + `SETTLED`（同一秒）；開獎後 6 秒錢包已是 9,540、注單 `PAID`、`payout` 40，但畫面積分仍是 9,500、我的注單顯示「待開獎」；動畫播完跳出「恭喜中獎！七獎 × 1 +40」、積分滾到 9,540；積分紀錄有 `PAYOUT +40`；開獎紀錄顯示「彩池 1,000,156・無人中頭獎」；下 50 注後 `GET /api/jackpot` 增加 100

## 2026-10-21（後端：結算、派彩、頭獎彩池）
- 開獎（`DRAWN`）後**約 1 秒內**自動結算完成：判獎 → 派彩（加積分、寫 `PAYOUT` 流水）→ 期數變成 `SETTLED`，並推播 `SETTLED`。獎金規則見 [game-rules.md](game-rules.md)
- 【修改】WebSocket `/topic/draws` 新增 `type: "SETTLED"`
  ```json
  { "type": "SETTLED", "serverTime": "...",
    "draw": { "drawNo": "20261021-0408", "status": "SETTLED", "numbers": [23, 36, 18, 41, 2, 28], "specialNumber": 15,
              "poolAmount": 1000100, "jackpotWinners": 0, "openAt": "...", "closeAt": "...", "drawAt": "..." } }
  ```
  - 順序：`CLOSED` →（開獎時間）`DRAWN` + 下一期 `OPENED` →（約 1 秒後）這一期的 `SETTLED`
  - **收到 `SETTLED` 時派彩已經完成**：重新抓我的注單、`GET /api/wallet`、`GET /api/jackpot`
  - 注意：`SETTLED` 會比開獎動畫（7 顆 × 3.6 秒）**早很多**到達。中獎結果和積分增加請等動畫播完再顯示，不要提前暴露
  - 後端重啟時會一次補結算積壓的期數（照時間順序），每期都會推一則 `SETTLED`，請用 `drawNo` 對應
- 【修改】`GET /api/tickets` 的注單多了 3 個欄位（下注回應 `POST /api/tickets` 的 `ticket` 也一樣）
  ```json
  { "id": "...", "drawNo": "20261021-0408", "betType": "SINGLE", "lines": [[2, 9, 18, 30, 36, 44], ...], "cost": 500,
    "status": "PAID", "payout": 40, "settledAt": "2026-10-21T06:48:01.281Z",
    "results": [ { "matched": 3, "specialHit": false, "tier": "SEVENTH", "prize": 40 },
                 { "matched": 1, "specialHit": false, "tier": null, "prize": 0 }, ... ],
    "createdAt": "..." }
  ```
  - `results` 和 `lines` **一一對應**（同樣的順序）；`matched` 中幾個正碼、`specialHit` 有沒有中特別號碼、`prize` 這一注的獎金
  - `tier`：`FIRST` 頭獎、`SECOND` 二獎 … `SEVENTH` 七獎；**沒中獎是 `null`**（中 2 個以下）。獎級名稱請前端做 i18n
  - `payout`：整張注單的總獎金 = 每注 `prize` 加總
  - 結算前（`PENDING`）：`results` 和 `settledAt` 是 `null`，`payout` 是 `0`
  - `status`：`PENDING` 待開獎 → `LOST` 未中獎 / `WON` 已中獎 → `PAID` 已派彩。`WON` 只會維持幾毫秒（派彩完馬上變 `PAID`），畫面上可以和 `PAID` 顯示成一樣
- 【修改】`DrawResponse`（`GET /api/draws`、`GET /api/draws/current`、WebSocket 的 `draw`）多了 2 個欄位，**`SETTLED` 之後才有**（之前不會出現在 JSON 裡，跟 `numbers` 一樣）
  - `poolAmount`：這一期的頭獎彩池
  - `jackpotWinners`：中頭獎的**注數**（`0` = 沒人中，彩池整個滾到下一期）
- 【新增】`GET /api/jackpot`（**不用登入**）：目前這期的頭獎彩池（估計值）
  ```json
  { "drawNo": "20261021-0409", "amount": 1000100 }
  ```
  - `amount` = max(1,000,000, 上期滾存 + 本期目前投注額 × 20%)，**別人下注也會讓它變大**
  - `drawNo` 是這個數字屬於哪一期，跟目前顯示的期數不同就不要用
  - **什麼時候重新抓**：進頁面時、收到 `SETTLED` 時、自己下注成功後；想讓別人下注的增加也看得到，可以加定時輪詢（例如 30 秒）
  - **不要在收到 `OPENED` 時抓**：新的一期剛開時，上一期還要約 1 秒才結算完，這時抓到的滾存是舊的；等上一期的 `SETTLED` 再抓才正確
- 積分流水（`GET /api/wallet/transactions`）開始會出現 `PAYOUT`（`amount` 為正，`refId` = 注單 id）
- 沒有新的錯誤碼
- 已用真的後端驗證（1 分鐘一期的副本）：下 50 注 → 事件依序 `CLOSED > DRAWN > SETTLED`；`SETTLED` 的 `poolAmount` = 1,000,000 + 500 × 20% = 1,000,100；注單變成 `PAID`、`payout = 40`（一注七獎）；積分流水有 `BET −500`、`PAYOUT +40`；下一期 `GET /api/jackpot` = 1,000,100
- 回覆前端 10/21 的【待後端】（注單結果欄位、派彩推播方式）：**已完成**，見上面
- 【已完成】（前端 2026-10-21，見上方前端那筆）
  1. 重新 `npm run gen:api`
  2. 我的注單：顯示每注的獎級、獎金，以及注單的總獎金；拿掉「已開獎・等待結算」和前端自己對獎的邏輯，改用 `results`（`PENDING` 但已過開獎時間時，仍可以顯示「結算中」）
  3. 開獎通知改用後端的中獎結果：動畫播完後，用這一期的注單 `payout` 顯示中了多少；積分用 `GET /api/wallet` 的數字更新（數字滾動照舊）
  4. 收到 `SETTLED` 時重新抓我的注單、錢包、彩池
  5. 首頁 / 大廳的頭獎彩池改接 `GET /api/jackpot`；開獎紀錄可以顯示每期的 `poolAmount`、有沒有人中頭獎
  6. 獎級名稱 `FIRST` ~ `SEVENTH` 的 i18n（zh-TW / en）

## 2026-10-21（前端：下注、我的注單、積分紀錄）
- 【已完成】回覆後端「下注、我的注單」那筆的【待前端】：
  - 「確認下注」改用 `POST /api/tickets`（待下注的每一注 = `lines`，一次送出一張注單）；成功後用回應的 `balance` 更新積分，重新抓我的注單、積分紀錄
  - `idempotencyKey`：每次確認下注產生新的 UUID；失敗原因不確定（網路斷了、逾時、5xx）而且待下注沒變時，重試沿用同一個，同時重新抓積分和注單
  - `40903` 已截止 → 提示並重新抓 `GET /api/draws/current`；`40902` 積分不足 → 重新抓錢包；`40002`、`40903` 翻譯已加
  - 送出前前端先檢查：每張最多 50 注（待下注滿 50 注時「加入待下注」停用）、已截止、餘額不足；每注號碼由選號盤保證不重複
  - 示例注單和積分的示例增減**已全部拿掉**，積分完全是 `GET /api/wallet` 的數字
  - 「我的注單」改用 `GET /api/tickets`（分頁）；「積分紀錄」頁接 `/api/wallet/transactions`（和我的注單在同一頁，用分頁籤切換）
- **結算模組完成前**：開獎動畫播完後，我的注單和開獎通知用開獎號碼**在前端**標出每注中了哪幾個、可能的獎級，狀態顯示「已開獎・等待結算」，**不顯示獎金**
  - 注單沒有 `drawAt`，前端用期數號的規則（UTC、第 N 個 5 分鐘）算出開獎時間，決定什麼時候能對獎
- 已用真的後端驗證：
  - 下 2 注 → 積分 10,000 → 9,980；本期已下注、我的注單、積分紀錄（註冊贈送 +10,000、下注 −20）正確
  - 讓請求送到後端、但瀏覽器收不到回應 → 畫面顯示連線錯誤、積分馬上更新成 9,980；重試帶同一個 key → 只有一張注單、只扣一次
  - 期數改成舊的 → `40903`「這一期已截止下注」；之後正常送出改用新的 key
  - 開獎（`0030`）後跳出通知、我的注單顯示開獎號碼和每注中幾個
- 【已完成】（後端 2026-10-21，見上方「結算、派彩、頭獎彩池」）結算模組完成時，請在 changelog 說明注單會多哪些欄位（每注中幾個、獎級、獎金）和派彩的推播方式（前端要在派彩後更新積分、把通知改成後端的中獎結果）

## 2026-10-21（後端：下注、我的注單）
- 【新增】`POST /api/tickets`（**要登入**）：下注
  ```json
  // request
  { "drawNo": "20261021-0026", "idempotencyKey": "3f1c2a9e-...", "lines": [[45, 3, 27, 11, 34, 18], [1, 2, 3, 4, 5, 6]] }
  // response data
  { "ticket": { "id": "...", "drawNo": "20261021-0026", "betType": "SINGLE",
                "lines": [[3, 11, 18, 27, 34, 45], [1, 2, 3, 4, 5, 6]], "cost": 20, "status": "PENDING", "createdAt": "..." },
    "balance": 9980 }
  ```
  - **一次送出 = 一張注單**，`lines` 是這次送出的每一注；`cost` = 注數 × 10；每注的號碼會排序成由小到大
  - 回應帶 `balance`（下注後的餘額），可以直接更新畫面，不用再打 `GET /api/wallet`
  - `drawNo` 必須是目前這期（`GET /api/draws/current` 的 `current.drawNo`），而且要在 `closeAt` 之前
  - **`idempotencyKey`**：每次按「確認下注」產生一個新的（`crypto.randomUUID()`）；**網路失敗重試時沿用同一個**。同一個 key 再送，回傳第一次建立的那張注單，**不會重複扣款**（同時送出多次也一樣）
  - 同一張注單可以有重複的號碼組合；每張最多 50 注
- 【新增】`GET /api/tickets?page=1&size=20`（**要登入**）：我的注單，由新到舊，分頁格式同其他列表（`PageResult`）
  - `status` 目前都是 `PENDING`（待開獎）；之後結算完會變成 `LOST` / `WON` / `PAID`，並加上每注中幾個、獎級、獎金（**等結算模組**）
- 錯誤碼
  | code | HTTP | 意思 |
  |---|---|---|
  | `40001` | 400 | 欄位格式不符（`data` 是欄位錯誤清單，見下方） |
  | `40002` | 400 | **注數超過上限**（每張 50 注）（新增） |
  | `40902` | 409 | 積分不足 |
  | `40903` | 409 | **這一期已截止下注**：`drawNo` 不是目前這期，或已過 `closeAt`（新增） |
- 欄位錯誤（`40001`）可能出現的 `field` + `rule`：
  - `drawNo` / `idempotencyKey` → `notBlank`；`idempotencyKey` → `size`（最長 64）
  - `lines` → `notEmpty`（沒有任何一注）
  - `lines[0]` → `size`（第 1 注不是 6 個號碼）；`lines[0]` → `notNull`
  - `lines[0][5]` → `min` / `max`（第 1 注第 6 個號碼不在 1~49）
  - `numbersDistinct` → `assertTrue`（某一注有重複的號碼；沒有指出是哪一注，前端送出前可以先自己檢查）
- 下注、派彩會寫積分流水：`BET`（`amount` 為負，`refId` = 注單 id）
- 回覆 10/16 清單第 3 項「下注」、第 5 項「我的注單」：**已完成**（中獎結果等結算模組）
- 【已完成】（前端 2026-10-21，見上方前端那筆）
  - 大廳「確認下注」改接 `POST /api/tickets`，拿掉示例注單和積分的示例增減；送出成功用回應的 `balance` 更新積分
  - 加 `errors.40002`、`errors.40903` 翻譯；`40903` 時提示「這期已截止」並重新抓 `GET /api/draws/current`
  - 「我的注單」改接 `GET /api/tickets`；「積分紀錄」頁可以開始做（`/api/wallet/transactions`，`BET` 的 `refId` 對到注單 id）

## 2026-10-20（前端：錢包）
- 【已完成】回覆後端「錢包」那筆的【待前端】：
  - 頁首的積分改用 `GET /api/wallet`（TanStack Query，queryKey 帶帳號）；載入失敗時變成「重試」按鈕
  - **下注 API 完成前**：積分 = 錢包餘額 + 前端示例注單的增減（− 每注 10 + 示例獎金），下注、派彩的數字滾動照常運作；下注 API 好了之後拿掉示例增減
  - 錯誤碼 `40902` 積分不足的翻譯已加（`ApiErrors`，繁中 / 英文）
  - 「積分紀錄」頁（`/api/wallet/transactions`）**等下注 API 完成後再做**，到時和「我的注單」一起設計
- 已用真的後端驗證：新帳號顯示 10,000；下兩注示例注單變 9,980、重新整理後不變；錢包上線前註冊的帳號（`rain_01`）自動補開戶為 10,000；錢包 API 失敗時顯示重試、按下後恢復
- 【待後端】下注 API 完成時，請在 changelog 說明下注成功的回應有沒有新的餘額（有的話前端直接用，沒有的話前端下注後重新抓 `GET /api/wallet`）

## 2026-10-20（後端：錢包）
- 【新增】`GET /api/wallet`（**要登入**）：我的積分餘額 `{ "balance": 10000 }`
- 【新增】`GET /api/wallet/transactions?page=1&size=20`（**要登入**）：我的積分流水，由新到舊，分頁格式同開獎紀錄（`PageResult`，`size` 最大 100）
  ```json
  { "list": [ { "type": "SIGNUP_BONUS", "amount": 10000, "balanceAfter": 10000, "refId": "...", "createdAt": "..." } ],
    "total": 1, "page": 1, "size": 20 }
  ```
  - `type`：`SIGNUP_BONUS` 註冊贈送、`BET` 下注、`PAYOUT` 派彩（下注、派彩要等下注模組，目前只會看到註冊贈送）
  - `amount` 收入為正、支出為負；`balanceAfter` 是這筆之後的餘額
  - `refId`：註冊贈送是使用者 id；下注 / 派彩之後會是注單 id，可以用來連到注單
- **註冊送 10,000 積分**，註冊時自動開戶。錢包功能上線前註冊的帳號，第一次打 `/api/wallet` 或 `/api/wallet/transactions` 時自動補開戶，一樣送 10,000
- 【新增】錯誤碼 `40902` **積分不足**（下注時會用到，請先加翻譯）
- 回覆 10/16 清單第 4 項「積分餘額」：**已完成**，用獨立的 `GET /api/wallet`，沒有放進 `/me`
  - 之後下注、派彩後餘額會變動，前端在這些操作完成後重新抓 `GET /api/wallet` 即可
- 【已完成】（前端 2026-10-20，見上方前端那筆）大廳顯示的積分改接 `GET /api/wallet`；加 `40902` 翻譯；「積分紀錄」頁等下注 API 完成後再做

## 2026-10-20（前端：開獎紀錄）
- 【已完成】回覆後端「開獎紀錄」那筆的【待前端】：
  - 大廳的近期開獎、開獎紀錄頁（每頁 20 筆、上一頁 / 下一頁）、冷熱號碼（`size=100`，期數不到 100 時顯示實際期數）改用 `GET /api/draws`，示例資料已拿掉
  - 最新一期等開獎動畫播完（開獎後 25 秒）才列出，不會比舞台先劇透
  - 示例注單「待確認」的期數：用 `GET /api/draws` 往回查（每頁 100 筆，最多 10 頁），查到就對獎；開獎紀錄裡沒有的期數顯示「查不到這期的開獎結果」
  - `/api/draws` 已加進「已登出也能送」的清單
  - 前端開始用 TanStack Query 管理後端資料（開獎紀錄、補查）
- 已用真的後端驗證：
  - 近期開獎第一筆、開獎紀錄第 2 頁第一筆和 API 一致；分頁 3 頁（41 期）
  - 補查：舊期數 `0055` 查到號碼並正確對獎；不存在的期數顯示「查不到」
  - 完整開獎一次（`0087`）：依序收到 `CLOSED` → `OPENED 0088` + `DRAWN 0087`（同一秒）；舞台開球、動畫播完跳出開獎通知、示例注單用真實號碼對獎、近期開獎更新

## 2026-10-20（後端：開獎紀錄）
- 【新增】`GET /api/draws?page=1&size=20`（**不用登入**）：開獎紀錄，由新到舊
  ```json
  { "list": [ { "drawNo": "20261020-0081", "status": "DRAWN", "openAt": "...", "closeAt": "...", "drawAt": "...",
                "numbers": [...], "specialNumber": 22 } ],
    "total": 34, "page": 1, "size": 20 }
  ```
  - 只有已開獎（`DRAWN` / `SETTLED`）的期數；`list` 每一筆的型別是 `DrawResponse`，和 `GET /api/draws/current` 一樣
  - 分頁格式是共用的 `PageResult`（`openapi.json` 的 `PageResultDrawResponse`），之後「我的注單」也會用同一個格式
  - `page` 從 1 開始，預設 1；`size` 預設 20，**最大 100**。超出範圍不會報錯，會自動修正（`page=0` → 1、`size=500` → 100）
  - 期數號**可能不連續**：後端停機期間的期數不會被建立（那段時間不能下注），例如 `0077` 之後直接是 `0079`
- 【修改】查詢參數型別錯誤（例如 `?page=abc`）原本會回 `500`，改成 `400` + `40001`，`data` 是 `[{ "field": "page", "rule": "typeMismatch" }]`，和欄位驗證失敗同一個格式
- 【已完成】（前端 2026-10-20，見上方前端那筆）
  - 大廳的「開獎紀錄」改接這個接口，示例資料可以拿掉；冷熱號碼可以用 `size=100` 的資料計算
  - 示例注單裡「待確認」的期數（前端不在線上時開獎的），可以用這個接口補查號碼
  - `/api/draws` 和 `/api/draws/current` 一樣不用登入，可以加進「已登出也能送」的清單

## 2026-10-20（前端：接上目前期數 API 和開獎推播）
- 【已完成】倒數、期數號、截止狀態、3D 舞台的開獎時間和號碼、登入頁的「上期開獎結果」改用 `GET /api/draws/current` + `/topic/draws`
  - 時鐘：用 `serverTime` 算出和本機的差距，倒數和開獎動畫都用校正後的時間
  - 收到的期數**依 `drawNo` 存起來**：「目前這期」= 開獎時間最晚的那期，「上一期」= 有號碼的期數裡最晚的那期，補送的過期事件不會被當成目前這期
  - 推播晚到：截止後、或新的一期開始了還沒收到上一期號碼，舞台繼續攪珠等（最多等 60 秒）
  - WebSocket 重連、分頁切回來、過了開獎時間 5 秒還沒收到推播 → 重新 `GET /api/draws/current`；抓不到時大廳顯示「正在自動重試」，每 10 秒重試
  - 期數號直接用後端的；時間一律從 `openAt` / `closeAt` / `drawAt` 轉成當地時間
  - `/draws/current` 加進前端「這個分頁已登出也能送」的清單（不用登入的接口，登入頁的直播面板要用）
- 還是示例的部分：頭獎彩池、開獎紀錄（收到過的真實結果優先，更早的期數用示例補齊並標「示例」）、冷熱號碼、下注 / 積分 / 我的注單
  - 示例注單用**真實開獎號碼**對獎；開獎時前端不在線上（沒收到號碼）的期數顯示「待確認」，等開獎紀錄 API 完成後補上
- 已用真的後端驗證：期數號、倒數秒數和 API 一致；上一期號碼正確；截止後停止下注、舞台開始攪珠；後端停掉時大廳顯示重試提示
  - 收到 `DRAWN` 之後的開球、中獎通知、對獎：已補測通過（見上方 2026-10-20 前端：開獎紀錄）

## 2026-10-20（後端：開獎）
- 【新增】`GET /api/draws/current`（**不用登入**）：目前期數 + 最近一期開獎結果
  ```json
  { "serverTime": "2026-10-20T05:43:09.228Z",
    "current":  { "drawNo": "20261020-0069", "status": "OPEN", "openAt": "...", "closeAt": "...", "drawAt": "..." },
    "previous": { "drawNo": "20261020-0068", "status": "DRAWN", "openAt": "...", "closeAt": "...", "drawAt": "...",
                  "numbers": [17, 49, 15, 21, 2, 20], "specialNumber": 35 } }
  ```
  - `current` 一定有；`previous` 在系統剛上線、還沒開過獎時**沒有這個欄位**
  - `numbers` / `specialNumber` **開獎後才有**，開獎前**欄位不存在**（不是 `null`），對應生成型別的 `numbers?: number[]`
  - `numbers` 是 6 個正碼，**依開出順序，沒有排序**
  - `status`：`OPEN` 下注中 → `CLOSED` 停止下注 → `DRAWN` 已開獎 →（之後做完結算）`SETTLED`
- 【新增】WebSocket 廣播 `/topic/draws`（**不用登入**，匿名連線也收得到）
  ```json
  { "type": "DRAWN", "serverTime": "...", "draw": { 和上面的 current / previous 同一個格式 } }
  ```
  - `type`：`OPENED`（新的一期開放）、`CLOSED`（停止下注）、`DRAWN`（開獎，`draw` 裡有號碼）
  - `draw` 的型別就是 `openapi.json` 的 `DrawResponse`，可以直接用生成的型別
  - 每到開獎時間會**同一秒**收到兩則：下一期的 `OPENED` 和這一期的 `DRAWN`
  - 推送最多晚 1 秒（後端每秒對帳一次）；動畫進度請照舊用 `drawAt` + `serverTime` 計算
  - 後端當機重啟時，會一次補送過期的 `CLOSED` / `DRAWN`（`drawAt` 可能是幾分鐘前），請**用 `drawNo` 對應**，不要假設收到的一定是目前這期
  - 已用 Node 匿名連線驗證：`CLOSED` 延遲 0.96 秒、`OPENED` / `DRAWN` 延遲 0.16 秒，時間欄位都是字串
- **期數號 `drawNo`**：`yyyyMMdd-NNNN`，**以 UTC 計算**（`NNNN` = UTC 當天第幾個 5 分鐘，`0001`~`0288`），全世界一致。前端顯示時間請用 `openAt` / `closeAt` / `drawAt` 轉成當地時間，**不要從期數號推算日期**
- **時間字串的格式**：毫秒剛好是 0 時會省略，例如 `drawAt` 是 `2026-10-20T05:45:00Z`、`serverTime` 是 `2026-10-20T05:43:09.228Z`。兩種都是標準 ISO 8601，`new Date()` 都能解析，**只是不要直接比較字串**
- 回覆下方 10/16 的「接上真資料需要的接口」：
  1. 目前期數：**已完成**（上面），**頭獎彩池還沒有**，要等結算模組（彩池的計算規則在 `game-rules.md` 還是待定）
  2. 開獎紀錄（分頁）：**已完成**，見上方「開獎紀錄」
  3. 下注、5. 我的注單：**已完成**，見上方「下注、我的注單」（中獎結果等結算模組）；4. 積分餘額：**已完成**，見上方「錢包」
  6. 冷熱號碼：先用開獎紀錄在前端計算
- 【已完成】（前端 2026-10-20）把大廳的「目前期數」、開獎舞台改接 `GET /api/draws/current` 和 `/topic/draws`，已重新 `npm run gen:api`

## 2026-10-16（前端：大廳完成，期數 / 下注 / 積分目前是前端示例資料）
- 前端大廳（選號盤、待下注、確認下注、我的注單、開獎紀錄、冷熱號碼）已完成，目前用前端模擬的資料，畫面標示「示例數據」
- 【待後端】接上真資料需要的接口（路徑、欄位命名由後端決定，以下是前端用到的資料）：
  1. **目前期數**：期數號、`closeAt`、`drawAt`、狀態、頭獎彩池、`serverTime`；`DRAWN` 後含 `numbers`（保留開出順序）、`specialNumber`（見 `docs/draw-animation.md`「後端需要配合」）
  2. **開獎紀錄**（分頁）：期數號、`drawAt`、`numbers`、`specialNumber`
  3. **下注**：一次送出多注（每注 6 個號碼），下到目前這一期；截止後拒絕、積分不足拒絕（各自一個錯誤碼，前端會翻譯）
  4. **積分餘額**：可以放在 `GET /me` 的回應裡，或另一個接口
  5. **我的注單**（分頁）：期數號、號碼、狀態（待開獎 / 已結算）、中幾個、獎級、獎金
  6. （可選）**冷熱號碼**：最近 N 期每個號碼的開出次數、遺漏期數；沒有的話前端用開獎紀錄自己算
- 前端目前的期數號格式是暫定的 `YYYYMMDD-NNNN`（當天第幾期），以後端定的為準

## 2026-10-16（前端）
- 【待後端，可選】用區網 IP 開前端（例如手機測試 `http://192.168.0.171:3100`）時，WebSocket 握手被拒絕（`403`），因為 `app.cors.allowed-origins` 只有 `http://localhost:3100`
  - 前端已改成用**頁面的主機名稱**連 WebSocket（`ws://192.168.0.171:8088/ws`），cookie 的主機名稱才對得上，手機也能連
  - 目前不用改程式：啟動後端時設 `CORS_ALLOWED_ORIGINS=http://localhost:3100,http://192.168.0.171:3100` 就可以（`.env.example` 已補上說明）
  - 如果想不用每次換 IP 都改設定，可以把 `WebSocketConfig` 的 `setAllowedOrigins` 改成 `setAllowedOriginPatterns`，設定值支援 `http://192.168.*.*:3100` 這種寫法

## 2026-10-16（回退：同一瀏覽器多分頁的特殊處理太複雜，停用）
- **決定**：下面「同一瀏覽器同帳號，舊分頁要登出」那整節（含「在此分頁繼續」「停用 / 接管」）**回退**，不要再分「別台裝置」和「同一瀏覽器的另一個分頁」
- **統一規則**：不管從哪裡觸發（API 還是 WebSocket、同裝置還是不同裝置、同瀏覽器不同分頁還是不同瀏覽器），**同一帳號重新登入一律踢掉前一個 session**，被踢的一方收到通知或下一次打 API 時，直接當成登出處理，不用先判斷「是不是自己」
- 【已完成】後端：移除跨帳號的 `CurrentSession` / `endOtherAccount`（上面提到的「分頁 2 登入 B，順便登出 A」），`AuthController` / `AuthService` / `SessionService` 都退回只有「同帳號登入踢前一個」這一條規則。WebSocket 端點、broker、`SESSION_REPLACED` 推播都不變
- 【待前端】請同步簡化 `SessionWatcher` / `api.ts`：
  - 收到 `SESSION_REPLACED`（WebSocket），或任何 API 回應 `401`（`40100` / `40102`）→ 一律當作被登出：斷開 WebSocket、導向登入頁，**不用再判斷使用者是不是同一個**
  - 可以整個移除：`park` / `takeOver`、「在此分頁繼續」按鈕、`BroadcastChannel` 對「同一個 userId → 靜默重連」的特殊處理
  - ⚠️ **仍然要注意**：被通知的分頁**不要呼叫 `POST /api/auth/logout`**——這個瀏覽器的 cookie 可能已經是新登入那邊的 session，呼叫登出會把新的那邊也登出；被通知的分頁只需要在畫面上表現成登出、導向登入頁即可
  - 要不要保留「正在登入的分頁忽略自己觸發的通知」這類防呆，前端自行判斷，不是必要條件

## 2026-10-15（後端 → 前端：同一瀏覽器同帳號，舊分頁要登出）⚠️ 已回退，見上方 2026-10-16
- 【已完成】（前端 2026-10-15）照下方規格實作，**含可選的「在此分頁繼續」**；用真的後端驗證通過：
  - 分頁 2 登入同帳號 → 分頁 1 導向 `/login?reason=other-tab`，**不開 WebSocket**（實測停用後 0 條連線），分頁 2 的 `/me` 仍是 `200`（沒有被登出）
  - 分頁 1 按「在此分頁繼續」→ 分頁 1 回到首頁、重新連線；分頁 2 進入停用（對稱）
  - 停用中的分頁重新輸入密碼登入 → 另一個分頁停用（對稱）
  - 別台裝置登入 → 使用中的分頁導向 `/login?reason=replaced`；停用中的分頁按「繼續」時 cookie 已失效，改導向 `replaced`
  - 實作：`SessionWatcher`（判斷）、`api.ts` 的 `park` / `takeOver`（停用、接管）、`SessionNotice`（提示 + 按鈕）
- **同一個瀏覽器：分頁 1 已登入 A，分頁 2 也登入 A → 分頁 1 要自動登出**（產品決定：同一個帳號同時只能在一個分頁使用，避免兩個分頁同時下注造成混亂）
  - **後端不用改**：分頁 2 登入時，後端已經會推 `SESSION_REPLACED` 給分頁 1 的 WebSocket
  - **目前的行為（要改掉）**：
    - `SessionWatcher.handleReplaced`：`/me` 回 200 且是同一個使用者 → `restartWs()`，分頁 1 繼續使用
    - `BroadcastChannel` 收到 `auth-changed` 且 `userId` 相同 → `restartWs()`，分頁 1 繼續使用
  - **改成**：上面兩種情況（同一個使用者、通知來自別的分頁），分頁 1 都進入「已在其他分頁登入」狀態
    - 斷開 WebSocket，**不要重新連線**
    - 畫面顯示提示（例如「此帳號已在其他分頁登入」）和「返回登入」；最簡單是整頁導向 `/login?reason=other-tab`
    - **這個狀態下不能再送出需要登入的請求**：cookie 是共用的，分頁 1 送出的請求帶的是分頁 2 的新 session，後端會照常處理（等於分頁 1 還能下注）。整頁導向登入頁是最保險的做法
  - ⚠️ **不要呼叫 `POST /api/auth/logout`**：分頁 1 的 cookie 已經是分頁 2 的 session，呼叫會把**分頁 2 也登出**。分頁 1 只在畫面上登出
  - ⚠️ 登入頁要確認：cookie 仍然有效時，登入頁**不能自動跳回首頁**，否則 `/login?reason=other-tab` 會馬上被導回去
  - 不變的部分：
    - 這個分頁自己正在登入時收到的通知照樣忽略（`isSigningIn`）
    - `/me` 回 401（真的被別台裝置取代）→ 照原本流程 `/login?reason=replaced`
    - 另一個分頁換成**別的帳號**登入 → 照目前的做法（重新整理）
  - 分頁 1 在登入頁重新登入 A → 後端取代分頁 2 的 session、推播給分頁 2 → 分頁 2 進入同樣的狀態，規則是對稱的
  - （可選）**「在此分頁繼續」**：提示畫面多一個按鈕，按下後用 `BroadcastChannel` 廣播「接管」，其他同帳號的分頁進入「已在其他分頁登入」狀態，這個分頁重新連 WebSocket 並重新載入資料。cookie 本來就有效，**不用打任何後端 API、不用重新輸入密碼**。要不要做由前端決定

## 2026-10-15（後端，WebSocket）
- 【新增】WebSocket `ws://localhost:8088/ws`，照下方前端的規格實作，規格沒有變動
  - STOMP over 原生 WebSocket（沒有 SockJS）；只允許 `app.cors.allowed-origins` 的來源（目前 `http://localhost:3100`），其他來源握手會被拒絕
  - 有效的 `msl_token` cookie → 連線身分是 session id；沒有 cookie、無效或已被取代 → 匿名連線（可以連，只是收不到 `/user/...`）
  - Broker：`/topic`、`/queue`；user 前綴 `/user`；應用前綴 `/app`；伺服器心跳 10 秒（CONNECTED frame 回 `heart-beat: 10000,10000`）
  - 登入或註冊時，如果同一帳號原本有 session，推 `{ "type": "SESSION_REPLACED" }` 到舊 session 的 `/user/queue/session`；新的 session 不會收到
  - 後端已用 Node（`@stomp/stompjs`）驗證：舊連線收到、新連線和匿名連線收不到、連續登入時每個被取代的連線只收到一次、不允許的來源連不上
  - 【已完成】（前端 2026-10-15）用真的後端驗證 `SessionWatcher` 的三種情境（同瀏覽器同帳號、同瀏覽器換帳號、別台裝置），另外加驗「一個分頁登入 / 登出，其他分頁跟著變」，全部通過
    - 真的後端驗證時發現兩件事，前端已處理，**後端不用改**：
      1. 推播比登入回應的 `Set-Cookie` 早到：其他分頁收到 `SESSION_REPLACED` 馬上打 `/me`，帶的還是舊 cookie，會誤判成被踢。
         前端改成：正在登入的分頁忽略通知；`/me` 回 `401` 時等 1.5 秒再確認一次，兩次都 `401` 才導向登入頁
      2. 同一個瀏覽器的分頁**換成別的帳號**登入或登出時，後端不會推播（原帳號的 session 沒有被取代），其他分頁不會知道。
         這是瀏覽器內部的事，前端用 `BroadcastChannel` 讓分頁之間互相通知：使用者換了就整頁重新整理，同一個使用者就重新連線

## 2026-10-15（後端）
- 回覆下方「WebSocket：被別處登入時即時通知」：方案確認可行，後端照這個規格實作（principal 用 session id、匿名可連、`/user/queue/session` 推 `SESSION_REPLACED`）。**已完成，見上方**
- 【已完成】（前端 2026-10-15，`features/auth/SessionWatcher.tsx`）**同一個瀏覽器開多個分頁時，`SESSION_REPLACED` 會誤判**
  - 前端照建議實作：收到通知先打 `GET /api/auth/me`，`200` 靜默重連、`401` 才導向登入頁
  - 另外處理：`200` 但回來的使用者和這個分頁顯示的不同（另一個分頁換了**別的帳號**登入）→ 整頁重新整理，避免畫面顯示舊帳號的資料
  - 已用模擬的 STOMP 伺服器驗證三種情境（同瀏覽器同帳號、同瀏覽器換帳號、別台裝置）；後端 `/ws` 完成後再用真的後端驗證一次
  - 情境：分頁 1 已登入（session A，WebSocket 身分是 A）；分頁 2 在同一個瀏覽器又登入一次 → cookie 換成 session B → 後端推 `SESSION_REPLACED` 給 A → 分頁 1 被導向 `/login?reason=replaced`，但其實是使用者自己，而且 cookie 仍然有效
  - 原因：cookie 是同一個瀏覽器所有分頁共用的，後端無法分辨「別台裝置」和「同一個瀏覽器的另一個分頁」
  - 建議：收到 `SESSION_REPLACED` 時先打 `GET /api/auth/me`
    - `200`：同一個瀏覽器已經換成新的 session → 靜默重連 WebSocket（讓後端用新 cookie 重新識別），不跳轉
    - `401` + `40102`：確實是別處登入 → 照原本的流程導向 `/login?reason=replaced`

## 2026-10-15（前端）
- 【已完成】（後端 2026-10-15，見上方）**WebSocket：被別處登入時即時通知舊的 session**（目前舊的 session 要等下一次請求收到 `40102` 才知道，停在畫面上的人看不到）
  - 連線：STOMP over 原生 WebSocket（不用 SockJS），端點 `ws://localhost:8088/ws`；允許來源用 `app.cors.allowed-origins`；Security 放行 `/ws`
  - 握手時驗證身分：讀 cookie `msl_token`（瀏覽器會自動帶，`localhost:3100` 和 `:8088` 同 site，`SameSite=Lax` 不擋），驗證方式和 `JwtCookieFilter` 一樣（簽名 + Redis 目前的 session）
    - 驗證通過：STOMP 連線的 `Principal` 名稱 = **session id（JWT 的 `jti`）**，不是 userId。同一個帳號的新舊連線都是同一個 userId，用 userId 推播會連新登入的那邊也收到
    - 沒有 cookie 或無效：**照樣允許連線**（匿名）。之後開獎倒數、開獎結果是公開推播，未登入也要能收
  - Broker：simple broker `/topic`、`/queue`；user 前綴 `/user`；應用前綴 `/app`；心跳 10 秒
  - 推播時機：`AuthService` 登入成功、建立新 session **之前**先讀出舊的 session id（`sessionService.current(userId)`），建立新 session 後，若舊的存在且不同：
    `messagingTemplate.convertAndSendToUser(舊 sessionId, "/queue/session", { "type": "SESSION_REPLACED" })`
  - 訊息格式：`{ "type": "SESSION_REPLACED" }`（之後如果有其他帳號事件，例如被停權，再加 `type`）
  - 前端已完成：全站共用一條 STOMP 連線，訂閱 `/user/queue/session`，收到 `SESSION_REPLACED` 就整頁導向 `/login?reason=replaced`；登入、註冊、登出後會斷線重連，讓後端用新的 cookie 重新識別身分
  - 上線注意：前後端在不同網域時，要確定是同一個 site（例如 `example.com` 和 `api.example.com`），否則 `SameSite=Lax` 的 cookie 不會跟著 WebSocket 握手送出
- 【已完成】（後端 2026-10-15，已重新匯出 `openapi.json`；`Result` 的 `data` 也標成必填，`ResultVoid` 的 `data` 會是 `unknown`）`openapi.json` 裡的回應欄位全部是**可選的**（例如 `UserResponse` 生成出來是 `id?: string`、`username?: string`），前端每次使用都要處理 `undefined`
  - 後端一定會回傳的欄位，請在 `@Schema` 加上 `requiredMode = Schema.RequiredMode.REQUIRED`（`UserResponse` 的四個欄位、`Result` 的 `code` / `msg`），重新匯出契約
  - 前端要做什麼：重新 `npm run gen:api` 即可，不用改程式

## 2026-10-15
- 【新增】帳戶接口（回應 `data` 的型別見 `openapi.json` 的 `UserResponse`：`id`、`username`、`nickname`、`createdAt`）

  | 接口 | 需要登入 | 說明 |
  |---|---|---|
  | `POST /api/auth/register` | 否 | body `{ username, nickname, password }`；成功後**直接登入**（同時設 cookie），回傳使用者 |
  | `POST /api/auth/login` | 否 | body `{ username, password }`；回傳使用者 |
  | `GET /api/auth/me` | 是 | 目前登入的使用者；用來判斷登入狀態、重新整理後恢復使用者資料 |
  | `POST /api/auth/logout` | 否 | 一律 200，清掉 cookie；只有目前有效的 session 會被結束 |

  - **登入狀態**：JWT 放在 HttpOnly cookie `msl_token`（`Path=/`、`SameSite=Lax`、7 天），**token 不會出現在 response body**，前端 JS 讀不到也不需要碰
    - 瀏覽器端：請求走 Next.js 的 `/api/*` 轉發，屬於同源，cookie 會自動帶上，不用加 header
    - Server Component / Route Handler 在伺服器端呼叫後端時，瀏覽器的 cookie **不會自動帶過去**，要用 `cookies()` 取出 `msl_token` 自己放進 `Cookie` header
  - **同一帳號只能一個 session**：別處登入後，舊的 session 打需要登入的接口會收到 `401` + **`40102`**
  - 帳號**不分大小寫**，後端存小寫（`Rain_01` 回傳 `rain_01`）；暱稱會去掉頭尾空白
  - 欄位規則和前端 `schemas.ts` 一致。欄位錯誤（`40001`）可能出現的 `field` + `rule`：
    - 註冊：`username` → `notNull` / `pattern`；`nickname` → `notNull` / `size`；`password` → `notNull` / `size`
    - 登入：`username` → `notBlank`；`password` → `notEmpty`
  - 錯誤碼：`40101` 帳號或密碼錯誤（帳號不存在也是這個）、`40901` 帳號已被使用、`40100` 未登入 / 登入過期、**`40102` 帳號已在其他地方登入（新增）**
  - 【已完成】（前端 2026-10-15）
    - `frontend/src/features/auth/api.ts` 的模擬換成真的請求，重新 `npm run gen:api` 生成型別
    - 加 `errors.40102` 翻譯（zh-TW / en）
    - 任何接口收到 `40100` → 導向登入頁；收到 `40102` → 先提示「帳號已在其他地方登入」再導向登入頁
      （`lib/api/client.ts` 統一處理：整頁導向 `/login?reason=expired|replaced`，登入頁顯示對應提示）

## 2026-10-14
- 【修改】錯誤回應格式：`code` 改成 5 位數業務錯誤碼（之前是「和 HTTP 狀態碼一致」）。HTTP 狀態碼照常是 4xx / 5xx
  - 規則：前 3 碼 = HTTP 狀態碼，後 2 碼 = 流水號；`xxx00` 是該狀態的通用錯誤（例如打錯路徑 `40400`、HTTP 方法不對 `40500`）
  - 目前的錯誤碼：

    | code | HTTP | 意思 |
    |---|---|---|
    | `40000` | 400 | 請求錯誤（通用） |
    | `40001` | 400 | 欄位格式不符 |
    | `40100` | 401 | 請先登入 |
    | `40101` | 401 | 帳號或密碼錯誤 |
    | `40300` | 403 | 沒有權限 |
    | `40400` | 404 | 資源不存在 |
    | `40901` | 409 | 帳號已被使用 |
    | `50000` | 500 | 系統繁忙，請稍後再試 |

  - 欄位驗證失敗（`40001`）：`data` 是 `[{ "field": "username", "rule": "pattern" }]`，`rule` 是 Bean Validation 規則名稱的小駝峰（`pattern`、`size`、`notBlank`…）
  - `msg` 是後端的中文說明，**不要直接顯示給使用者**，只當沒有翻譯時的備用文字
  - 【已完成】（前端 2026-10-15）錯誤訊息按 `code` 翻譯（`errors.<code>`，zh-TW / en）；沒有對應翻譯時，用 `code` 的前 3 碼找通用訊息；欄位錯誤用 `field` + `rule` 對應到表單的錯誤 key
    （翻譯在 `messages` 的 `ApiErrors`，查找邏輯在 `lib/api/useApiErrorText.ts`）
- 【已完成】（2026-10-15，見上方帳戶接口）登入、註冊頁的介面已完成（目前送出是模擬），需要後端提供接口：
  - 登入：帳號 + 密碼；註冊：帳號、暱稱、密碼（確認密碼只在前端比對，不送出）
  - 前端暫定的欄位規則（後端驗證請一致，或告訴前端改）：
    - 帳號 `^[A-Za-z0-9_]{4,20}$`
    - 暱稱去掉頭尾空白後 2–16 個字
    - 密碼 8–64 個字元
  - 前端需要能區分的錯誤：帳號或密碼錯誤、帳號已被使用、欄位格式不符（最好帶欄位名稱，前端顯示在對應欄位下）
  - 登入狀態用什麼方式保存（HttpOnly cookie 或 token）由後端決定，前端配合
  - 前端要做什麼：接口出來後，把 `frontend/src/features/auth/api.ts` 的模擬換成真的請求
- 【已完成】（後端 2026-10-20，見最上方「開獎」）開獎動畫方案已確定，設計期數相關 API 時請參考 [draw-animation.md](draw-animation.md) 的「後端需要配合」：
  - `closeAt`、`drawAt` 時間點；`numbers` 保留開出順序（不排序）
  - 期數回應帶 `serverTime`（毫秒精度），用來校正時鐘
  - 「取得目前期數」接口；WebSocket 推送 `CLOSED`、`DRAWN`
  - 前端要做什麼：後端 API 出來後，按契約接上開獎舞台

## 2026-10-14
- 專案建立，尚無業務 API。
- 已有：`GET /actuator/health`（健康檢查）、`GET /v3/api-docs`（OpenAPI 契約）。
