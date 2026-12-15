# AuroraPlus

> **One plugin instead of thirty.** Economy, market, auction, stock market, bank, Residence-style land claims, **20 minigames on 57 maps**, full admin toolkit and **328 commands** — every single one of them with a GUI. Runs on **Paper 1.16.5 → 26.3**.

---

## Why AuroraPlus

Running a Minecraft server usually means stacking 20–30 plugins: an economy plugin, a shop plugin, an auction plugin, a claims plugin, a minigame plugin, an admin tools plugin, a chat plugin, a hologram plugin… each with its own config, its own permissions, its own bugs, and its own performance cost.

AuroraPlus puts all of it in **one jar, one config, one permission tree**, drawn in one consistent visual style. Install it, run `/menu`, and the whole server is operable from chest GUIs — players never have to memorise a command.

- **Zero hard dependencies** — SQLite, H2 and MySQL drivers are all bundled, so a bare Paper server works out of the box.
- **One entry point** — `/menu` opens a 40-icon hub; everything else is one click away.
- **328 commands**, all documented, all with in-game help.
- **One permission tree** — `auroraplus.util.*` for players, `auroraplus.ops.*` for staff.
- **One jar for every version** — 1.16.5 through 26.3, both the old `1.21.x` scheme and the new 2026 `26.x` scheme.

---

## Features

### Economy & trading
Market with per-player listing limits and tax, auction house, system shop with categories, sign shops, stock market with limit orders, bank with savings and loans, credit cards and debit cards, item worth table (`/worth`, `/sell`), treasury, economy ledger, daily check-in, player-to-player payments, baltop, `/roll` dice and `/slot` slot machine, lottery, and a transaction recorder viewable through `/market transaction`.

### Land claims (Residence style)
Cube-based claims with a wooden hoe selection, **8 permission nodes** (`build` `destroy` `use` `container` `enter` `move` `tp` `anchor`) and **40 flags** (`pvp`, `explosion`, `tnt`, `fire`, `piston`, `trample`, `mob-spawning`, `keep-inventory`, `no-fly`, `no-command`, `no-chat`, …). Sub-zones inherit from parents, per-player and per-group permissions, sale/rent market, area and count limits by permission.

**`/doorlock`** — lock any wooden door, trapdoor or fence gate and unlock it by password, fingerprint whitelist or a physical key item.

### 20 minigames, 57 maps
`SPLEEF` `TNTRUN` `SUMO` `PARKOUR` `LMS` `KOTH` `OITC` `TNT_TAG` `MUSICAL_CHAIRS` `HOT_POTATO` `RED_LIGHT` `SNOWBALL` `HIDE_SEEK` `DUEL` `DEATH_RUN` `PILLARS` **`BEDWARS`** **`LUCKY_PILLARS`** **`WATER_CUBE`** **`GOST`**

Maps are auto-synced from a configurable map library on first start (`minigames.map-base-url`), so a fresh server has playable arenas in minutes. Drop your own world folder in with an `arena.yml` and it is picked up automatically.

### Gost — infection mode
A full Ghost / CrossFire-style infection mode built in, not a stripped-down extra: mother-ghost selection, infection chains, human survivors, 20-second prep phase, 420-second rounds, entry fee flowing into the prize pool, and payouts split by survival time and infection count. Nineteen managers drive the round — area, team, bot, item spawn, action bar, heartbeat, dark effect, divine guardian, ghost particles, saturation, sound and particle compat. The map world mounts as a standalone world with three-tier lookup: **map library → `gost_map` in the server root → map bundled in the jar**. Players use `/gost`, staff use `/gostadmin`.

### Admin toolkit
Player panel, profiles, `/inspect` block audit, `/xraycheck` mining ratio, `/altcheck` alt detection, chat/command logs with staff chat, `/adminmode`, `/lockdown`, `/freeze`, `/vanish`, jail, mute/warn/ban system with IP bans, maintenance mode, whitelist GUI, auto-restart with countdown, world backup, chunk pre-generation, entity/lag diagnostics, `/ap reload`.

### World tools
World create/unload/teleport/spawn/difficulty/seed, time and weather control with locking, chunk/block/biome/light/slime-chunk/structure inspection, world border.

### Build helpers
`/fill2` `/walls` `/sphere` `/path` `/buildcopy` `/mirror` `/undo` (10-step undo) `/blueprint save|load` — fast placeholder building without WorldEdit.

### Social & fun
Guilds with treasury, teams, marriages, duels, friends, party, **offline mailbox with items and money attached**, reports, nicknames, name/chat colours, prefixes and suffixes, particles, wings, pets, mounts, holograms, NPCs, statues, emoji, jokes, riddles, note-block music.

### Quality of life
Coordinates HUD, potion HUD, durability warnings, auto-respawn, death point return, quick equip, hunger lock, vein mining, auto torch, furniture seats, portable crafting stations, backpack, hotbar presets, item renaming/lore/glow, calculator, dice, timers, to-do list, and 100 more.

---

## Installation

1. Drop the `AuroraPlus` jar into `plugins/`.
2. Restart the server — **Paper or a Paper fork, 1.16.5 – 26.3**.
3. Run `/menu` in game.

Optional soft dependencies: **Vault** (use another economy), **PlayerPoints** (points currency), **PlaceholderAPI** (placeholders).

Everything is generated on first start:

```
plugins/AuroraPlus/
├── config.yml        # 30 sections, everything is a switch
├── AuroraPlus.db     # SQLite (auto-falls back to H2)
├── blueprints/       # saved structures
├── backups/          # world backups
├── gost/             # Gost config, areas, language files
└── minigames/worlds/ # downloaded and user-supplied arenas
```

## Configuration

`config.yml` is split into 30 documented sections. The three you will touch first:

| Section | What it does |
|---|---|
| `features` | Master switches — one `true/false` per subsystem (market, auction, bank, claims, stock, minigames, gost, …) |
| `extra` | 50 quality-of-life switches (welcome title, fall protection, water breath, anti-spam, command cooldown, …) |
| `features100` | Numbers for the extended set — quest reward, salary, investment rate, loan interest, lottery price and pool |

`database.type` supports `AUTO`, `SQLITE`, `H2` and `MYSQL`. `AUTO` starts with SQLite and silently falls back to the bundled H2 when the native library cannot load (Android hosts, stripped JREs).

Apply changes with `/ap reload` — no restart needed for most sections.

## Permissions

- Players get `auroraplus.util.*` by default (`default: true` in plugin.yml).
- Staff get `auroraplus.ops.*` (`default: op`).
- Minigames: `gost.use` / `gost.player` / `gost.join` / `gost.leave` / `gost.admin`, plus `auroraplus.minigame.use` / `.admin`.
- Extras: `auroraplus.world.admin`, `auroraplus.whitelist.admin`, `auroraplus.restart.admin`, `auroraplus.residence.large` / `.huge` / `.vip` for bigger claims.
- One-liner for LuckPerms: `/lp group admin permission set auroraplus.admin true`

## Compatibility

| | |
|---|---|
| Server | **Paper or a Paper fork** (Purpur, Pufferfish, Leaf, Gale, Airplane…) |
| Minecraft | **1.16.5 – 26.3** — covers `1.16.x`–`1.21.11` and the 2026 `26.1` / `26.2` / `26.3` scheme (`api-version: '1.16'`) |
| Java | 1.16.5 → **16** · 1.17–1.20.4 → **17** · 1.20.5–1.21.11 → **21** · 26.1+ → **25** |
| Tested on | Paper **26.3** (Java 25), Purpur **1.21.11** (Java 21), Paper **1.16.5** (Java 16) |
| Spigot / CraftBukkit | **Not supported** — uses Adventure components and Paper-only methods |
| Folia | **Not supported** (`folia-supported: false`) |
| Dependencies | None required |
| Bundled Gost map | Generated on 1.21.11 (chunk DataVersion 4790). Below 1.21.11 the plugin skips it and asks you to supply your own arena — newer chunks crash older servers. |

## Recommended presets

**Survival** — everything on, `features.claim: false` (use the newer `/res`), `auth.enabled: true` on offline-mode servers.
**Minigames network** — turn off market/bank/stock/claims, keep `minigames` and `extra`.
**Bedwars-only** — keep only `minigames`, then `/mg join BEDWARS`.
**Economy / RPG** — `economy.provider: INTERNAL`, `economy.tax-percent: 5`, tune `features100`.

## Links

- Documentation / wiki: https://github.com/catmeowgo/auroraplus-wiki
- Source code: https://github.com/AuroraGamesStudio/AuroraPlus
- Bug reports: open an issue or contact the author

## Network usage

AuroraPlus makes **one** kind of outbound request, and only when you leave it enabled:

- `minigames.auto-download: true` (default) — on first start, if the minigame map folder is empty, the plugin fetches the map pack index (`maps.json`) and one zip per map from `https://api.catmeowgo.top/maps/`. This is a one-way download of world data. Point `minigames.map-base-url` at your own mirror, or set `auto-download: false` to disable it entirely.
- **No telemetry, no analytics, no update pings, no player/server data of any kind is transmitted.** Database, backups, logs and player records stay on your machine.

The distributed jar is **not obfuscated** — class, method and field names are fully readable, so you can audit exactly what it does before running it.

## Bundled third-party libraries

AuroraPlus bundles three JDBC drivers so a bare server needs no database plugin. They are the unmodified upstream Maven artifacts, unpacked into the jar:

| Library | Version | License | Upstream |
|---|---|---|---|
| SQLite JDBC (`org.xerial:sqlite-jdbc`) | 3.45.x | Apache-2.0 | https://github.com/xerial/sqlite-jdbc |
| H2 Database Engine (`com.h2database:h2`) | 2.x | MPL-2.0 or EPL-1.0 | https://github.com/h2database/h2database |
| MySQL Connector/J (`com.mysql:mysql-connector-j`) | 8.x | GPL-2.0 with Universal FOSS Exception | https://github.com/mysql/mysql-connector-j |

No code in these packages was modified. Their native libraries (`.so` / `.dll` / `.dylib`) are included as shipped upstream — that is why the jar is ~23 MB instead of ~5 MB. If your host prefers to supply its own drivers, set `database.type` to match an already-present driver and the bundled ones are simply unused.

Everything else in the jar is original AuroraPlus code, published under GPL-3.0 at https://github.com/AuroraGamesStudio/AuroraPlus.

## License

GPL-3.0. Redistribution of modified builds must keep the original attribution.

---

## 中文简介

**一个插件干掉三十个。** 经济、市场、拍卖、股市、银行、Residence 风格领地（8 项权限 + 40 个旗标）、**20 种小游戏 × 57 张地图**、完整管理工具，共 **328 条命令**，全部带 GUI，支持 **Paper 1.16.5 ~ 26.3**。

- 只装一个 jar，SQLite / H2 / MySQL 三套驱动全部内置，无强制依赖
- `/menu` 一页 40 个图标，玩家不用背指令
- 首次启动自动生成 30 段配置，`/ap reload` 热重载
- 同一份 jar 从 1.16.5 跑到 26.3，旧命名（1.21.x）与新命名（26.1 / 26.2 / 26.3）都认
- 328 条命令、5.7 万行源码

**新增**：Gost 生化对抗作为第 20 种小游戏内置（鬼抓人 / CF 生化，母体鬼感染人类，入场费进奖池），地图走小游戏地图库分发；领地门锁 `/doorlock` 支持密码 / 指纹 / 钥匙三种解锁。

**Java 对照**：1.16.5 用 Java 16，1.17~1.20.4 用 Java 17，1.20.5~1.21.11 用 Java 21，26.1 及以上用 Java 25。

**服务器类型预设**：生存服全开（领地改用 `/res`）、小游戏服只留 `minigames`、纯起床战争 `/mg join BEDWARS`、经济服调 `economy.tax-percent` 与 `features100`。

**网络访问**：唯一的联网行为是首次启动时从 `https://api.catmeowgo.top/maps/` 下载小游戏地图包（`auto-download: true` 时；可改成自己的镜像或关掉）。**没有遥测、没有统计上报、不上传任何服务器或玩家数据。** 分发的 jar 未混淆，类名方法名全部可读，可自行反编译审计。