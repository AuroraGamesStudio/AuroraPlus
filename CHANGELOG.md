# 1.9.0 — First public release

**One plugin instead of thirty.**

AuroraPlus is a complete server suite in a single jar: economy, market, auction house, stock market, banking, Residence-style land claims, 20 minigames, a full admin toolkit and 328 commands — every one of them with a GUI. No hard dependencies, no companion plugins, one config file, one permission tree.

A typical Paper server ends up stacking 20–30 plugins for this feature set: an economy plugin, a shop plugin, an auction plugin, a claims plugin, a minigame plugin, an admin tools plugin, a chat plugin… each with its own config file, its own permissions, its own bugs and its own tick cost. AuroraPlus puts all of it in one jar drawn in one consistent visual style. Install it, run `/menu`, and the whole server is operable from GUIs — players never have to memorise a command.

This is the first public build. Everything below is included.

---

## Requirements

| | |
| --- | --- |
| **Server** | Paper or a Paper fork (Purpur, Pufferfish, Leaf, Gale, Airplane…) |
| **Not supported** | Spigot / CraftBukkit — the plugin uses the Adventure component API and Paper-only methods |
| **Not supported** | Folia — `folia-supported: false`, the plugin relies on the main-thread scheduler |
| **Minecraft** | 1.16.5 → 26.3, covering both the old scheme (1.16.x–1.21.11) and the 2026 year-based scheme (26.1 / 26.2 / 26.3 …) |
| **Java** | 1.16.5 → Java 16 · 1.17–1.20.4 → Java 17 · 1.20.5–1.21.11 → Java 21 · 26.1+ → Java 25 |
| **Tested on** | Paper 26.3 (Java 25), Purpur 1.21.11 (Java 21), Paper 1.16.5 (Java 16) |
| **Optional** | Vault, PlaceholderAPI, PlayerPoints — none required, features degrade gracefully |
| **Database** | SQLite (default), H2 and MySQL drivers bundled — nothing to install |

---

## Economy

- Multi-currency registry with one default currency, per-world balance support
- `/balance`, `/pay`, `/baltop` with pagination
- Salary payouts on a timer, tax collection, server treasury
- Full transaction ledger — every deposit and withdrawal recorded with a balance-after snapshot
- Vault bridge: acts as or consumes the Vault economy provider when Vault is present
- Daily check-in with streak rewards
- Item worth table: `/worth` prices what's in your hand, `/sell` converts items to money
- Sub-commands under `/eco`: team, **marriage**, voucher, tax, salary, ticket, pricecheck, networth, budget, loan, invest

## Market & trading

- **Player market** — per-player listing limits, listing tax, expiry, search, category filters
- **Auction house** — timed auctions with bid increments and outbid notifications
- **System shop** — categorised buy/sell GUI with stock limits
- **Sign shops** — chest shops by placing a sign (line 1 `[市场]`, line 2 price, line 3 quantity)
- **Stock market** — 5 default tickers (AURORA, CAT, TOY, ICE, MOON), price simulation, limit orders, portfolio GUI
- **Lottery** — pooled draw with scheduled results and history
- **Gambling** — `/roll [max]` dice and `/slot [amount]` slot machine
- **Transaction recorder** — every listing, sale, bid and refund logged and viewable via `/market transaction`, 30-day retention (configurable)

## Banking & finance

- Savings accounts with interest accrual
- Loans with credit scoring, repayment schedules and default handling
- Credit cards with spending limits and billing cycles
- Debit cards linked to balances
- Net-worth calculation across cash, bank, stocks and items
- `/finance` GUI hub for everything above

## Land claims (Residence style)

- 8 permission types plus 40 flags per claim (containers, use, movement, explosions…)
- Sub-claims with inheritance
- Claim renting and selling
- Full GUI management: resize, rename, add/remove members, toggle flags
- Boundary visualisation, enter/leave notifications
- **`/doorlock`** — lock any wooden door, trapdoor or fence gate. Three unlock modes: password, fingerprint (whitelist) and physical key

## Minigames — 20 game types

Every game runs on the shared map library with lobby, queue, countdown, live scoreboard, spectator mode and automatic reward payout.

| Game | Description | Players |
| --- | --- | --- |
| **Spleef** 雪块坠落 | Break the blocks under your opponents | 2–16 |
| **TNTRun** TNT 跑酷 | Every block you stand on disappears | 2–16 |
| **Sumo** 相扑 | Push your opponent off the ring, no weapons | 2–12 |
| **Parkour** 跑酷 | Start to finish, fall and restart | 1–16 |
| **LMS** 生存竞技 | Last player standing | 2–16 |
| **KOTH** 占点之王 | Hold the centre for 30 seconds | 2–16 |
| **OITC** 一箭封喉 | One arrow, one kill | 2–16 |
| **TNT Tag** TNT 捉人 | Tagged players become lit TNT | 2–16 |
| **Musical Chairs** 抢椅子 | Grab a seat when the music stops | 2–12 |
| **Hot Potato** 烫手山芋 | Pass the exploding potato | 2–12 |
| **Red Light** 一二三木头人 | Green light, red light, reach the finish | 1–16 |
| **Snowball** 雪球大战 | Two teams, snowballs, elimination | 4–16 |
| **Hide & Seek** 躲猫猫 | Hide for 20 seconds, then get caught | 2–16 |
| **Duel** 决斗 | 1v1, winner stays | 2 |
| **Death Run** 岩浆上涨 | Lava rises, climb higher | 2–16 |
| **Pillars** 生存柱 | Your pillar crumbles, last one up wins | 2–16 |
| **Bed Wars** 起床战争 | Break the beds, then break the team | 2–8 |
| **Lucky Pillars** 幸运支柱 | Random item drop every 8 seconds | 2–16 |
| **Water Cube** 心跳水立方 | Jump from the tower into the pool — miss and you're out | 1–16 |
| **Gost** 生化对抗 | Infection mode — the mother ghost infects humans, survivors win | 2–16 |

**Map distribution:** maps are served from a remote JSON map library (`minigames.map-base-url`), versioned and downloaded on demand into `plugins/AuroraPlus/minigames/worlds/`. 57 maps ship in the public library; each is a world folder plus an `arena.yml` describing spawns, teams, beds and boundaries. Drop your own world in with an `arena.yml` and the plugin picks it up automatically.

### Gost 生化对抗 (infection mode)

A full Ghost / CrossFire-style infection mode built into the jar, not a stripped-down extra:

- Mother-ghost selection, infection chains, human survivors, ghost victory when all humans fall
- 20-second prep phase, 420-second rounds, configurable min/max players
- Entry fee flows into the prize pool; payout split by survival time and infection count
- Per-round scoreboard, action bar status, spectator handling, sound and particle feedback
- Sprint spear prop — long-spear appearance on 1.21.4+, trident appearance below
- 19 managers driving the round: area, selection, team, player, game, bot, economy, item, item-spawn, action-bar, heartbeat, dark effect, divine guardian, ghost particle, saturation, particle compat, sound compat, language, config
- Map world auto-mounts as a standalone world with three-tier lookup: **map library → `gost_map` in the server root → map bundled in the jar**
- Surface scanning samples the centre and four corners to compute floor/ceiling, so a map without `level.dat` spawn data still gets a correct playable area
- `/gost` for players (join, leave, info, help), `/gostadmin` for staff (start, stop, load, enable, area, items, economy)

## Social

- **Friends** — list, online status, one-click teleport requests
- **Parties** — invite flow, leader transfer, shared chat channel
- **Private messages** — `/msg`, `/reply`, social spy for staff
- **Mailbox** — offline mail with items and money attached, delivered on next login, GUI inbox (`/mail`)
- **Guilds** — create, invite, ranks, guild bank, MOTD, member management
- **Marriage** — via `/eco marriage`
- **Reports** — `/report <player> <reason>` with a staff review queue

## Administration

- **Bans** — temp bans, IP bans, ban history with reasons
- **Mute / warn / kick** — with escalation thresholds and auto-punish
- **Jail** — cells, sentences, scheduled release, escape prevention
- **`/history`** — full player profile: joins, punishments, transactions, chat log
- **`/invsee`, `/enderchest`** — inspect online inventories; offline editing
- **Admin mode** — creative + flight + vanish in one toggle
- **World management** — create, load, unload, teleport across worlds
- Whitelist management, `/sudo`, chat clearing, broadcast
- **Auto-restart** — scheduler with countdown warnings
- **Scheduled backups** — with rotation and retention
- **Lag cleaner** — configurable interval with warnings before clearing

## Tools & quality of life

- **Iron block elevator** — stand on an iron block, jump or sneak to travel up/down (`/elevator`)
- **Build tools** — `/copy` duplicates the surrounding area and pastes it, `/mirror` mirrors a build across an axis, `/blueprint save|load` stores builds across worlds
- **`/recipe`** — search any crafting recipe in a GUI
- **`/seat`** — right-click stairs or slabs to sit
- **`/hud`** — toggle compass, coordinates, clock, ping, TPS and more
- **`/note`** — personal scratchpad with list and clear
- **Teleport suite** — `/tpa`, `/tpahere`, `/back`, `/spawn`, `/warp`, `/home`, `/rtp`
- **Homes** with per-rank limits
- **Chat & display** — formatting, join/leave messages, tab list, sidebar scoreboard, MOTD
- **Announcer** — timed rotating broadcasts with interval and random order
- Item tools (`/itemname`, `/itemlore`, `/itemflag`), real-name lookup, player heads

---

## Technical

- **328 commands**, all documented in `docs/COMMANDS.md`, all with in-game help pages
- **273 classes, ~57,000 lines**, one jar — no shaded libraries to conflict with other plugins
- **30 config sections**, every module individually switchable via `features.*`
- **One permission tree** — `auroraplus.util.*` for players, `auroraplus.ops.*` for staff, `gost.*` for minigames
- **Bundled SQLite / H2 / MySQL drivers** — no database plugin needed; MySQL for networks
- **Async I/O** — database writes and map downloads never block the main thread
- **Version-agnostic material resolution** — blocks and items resolve through `Material.matchMaterial`, so one jar runs from 1.16.5 to 26.3 without version-specific modules
- **Unified version parser** — handles both `1.21.11-R0.1-SNAPSHOT` and the new `26.3.build.277-stable` format, so version-gated features switch correctly on 26.x
- **Open source** under GPL-3.0

---

## Known limitations

- **Spigot / CraftBukkit will not work.** AuroraPlus calls Adventure components and Paper-only methods (`sendActionBar`, `kick(Component)`, `broadcast(Component)`) with no reflection fallback — it throws at runtime, it does not merely misrender.
- **Folia is not supported.** `BukkitScheduler` is used in 74 places across 41 files, and Folia removed it entirely.
- **The bundled Gost map requires 1.21.11+.** It was generated on 1.21.11 (chunk DataVersion 4790); older servers refuse newer chunks and crash the main thread. On 1.16–1.21.10 the plugin skips the bundled map and logs a hint instead — supply your own world in `plugins/AuroraPlus/minigames/worlds/` or in `gost_map/` at the server root.
- **26.4 is untested.** Paper only ships ALPHA builds for it at the time of this release.

---

## Links

- Source & issues: https://github.com/AuroraGamesStudio/AuroraPlus
- Wiki & docs: https://github.com/catmeowgo/auroraplus-wiki
- Website: https://allay.cc.cd

> **For servers in mainland China:** the map library is hosted at `api.catmeowgo.top`. If downloads are slow, mirror `minigames.map-base-url` to your own CDN, or drop map folders into `plugins/AuroraPlus/minigames/worlds/` manually.