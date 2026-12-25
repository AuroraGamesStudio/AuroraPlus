# AuroraPlus

**一个 jar 顶三十个。** Minecraft Paper / Purpur **1.16.5 ~ 26.3** 综合服务器插件 —— 经济、市场、拍卖、股市、银行、领地、20 种小游戏、完整管理工具，共 **328 条命令**，全部自带 GUI。

- 适用服务端：**Paper 及其下游**（Paper / Purpur / Pufferfish / Leaf / Gale 等）
- 当前版本：**1.9.0**
- 单一 jar 即可运行；Vault / PlaceholderAPI / PlayerPoints 存在时自动对接
- 内置 SQLite / H2 / MySQL 三套驱动，腐竹不用再装数据库插件

## 运行环境

| 项目 | 要求 |
| --- | --- |
| 服务端 | **Paper 或 Paper 下游**（Purpur / Pufferfish / Leaf / Gale / Airplane 等）。<br>**Spigot、CraftBukkit 不支持**：代码使用 Adventure 组件 API 与 Paper 增强接口，原版 CraftBukkit 上会 `NoClassDefFoundError` |
| Folia 服务端 | **不支持**（`folia-supported: false`，插件依赖主线程调度） |
| Minecraft 版本 | **1.16.5 ~ 26.3**（`api-version: '1.16'`），同时兼容旧命名体系（1.16.x ~ 1.21.11）与 2026 年起的年份命名体系（26.1 / 26.2 / 26.3 …） |
| Java | 1.16.5 → **Java 16**；1.17 ~ 1.20.4 → **Java 17**；1.20.5 ~ 1.21.11 → **Java 21**；**26.1 及以后 → Java 25** |
| 实测通过 | Paper **26.3**（Java 25）、Purpur **1.21.11**（Java 21）、Paper **1.16.5**（Java 16） |
| Gost 内置地图 | 随 jar 附带的地图由 **1.21.11** 生成，服务端低于 1.21.11 时自动跳过释放（避免旧版读新格式区块直接崩服）；1.16 ~ 1.21.10 请自备地图，放进 `plugins/AuroraPlus/minigames/worlds/` 或服务端根目录的 `gost_map/` |
| 软依赖（可选） | Vault（经济对接）、PlaceholderAPI（变量）、PlayerPoints（点券）—— 缺失也能跑，功能自动降级 |

## 下载

发布版本见 [Releases](../../releases)：

| 文件 | 说明 |
| --- | --- |
| `AuroraPlus-1.9.0.jar` | **未混淆**发布版，推荐。类名方法名全可读，可反编译审计 |
| `AuroraPlus-1.9.0-obf.jar` | 混淆版，类名压缩，功能完全一致 |
| `AuroraPlus-1.9.0-src.zip` | 源码快照 |

把 jar 丢进 `plugins/` 重启即可。首次启动自动生成 `config.yml`（30 段配置）和数据库文件。

## 功能概览

| 模块 | 内容 |
| --- | --- |
| 经济 | 货币、余额、转账、工资、税收、国库、贷款、信用卡、储蓄卡、净资产 |
| 市场 | 一口价市场、拍卖、限价单、股票、商店、收购箱、签到、彩票、赌玩 |
| 领地 | Residence 风格：8 项权限 + 40 个旗标、子区域、租售、GUI 管理 |
| 社交 | 好友、组队、私聊、邮件、公会、结婚、举报 |
| Gost 生化 | 鬼抓人 / 猫抓老鼠 / CF 生化模式整合：入场费进奖池、按存活时间与感染人数分奖金、地图世界自动挂载 |
| 小游戏 | **20 种**玩法 × 57 张地图：起床战争、幸运支柱、心跳水立方、雪块坠落、跑酷、占点之王、躲猫猫、Gost 生化… |
| 管理 | 处罚、封禁、监狱、玩家档案（`/history`）、玩家管理面板（`/players`，可直接拿取/放入对方背包与末影箱）、世界管理、白名单、自动重启、定时备份 |
| 工具 | 铁块电梯、建筑复制（`/buildcopy`）、镜像、蓝图、HUD、便签、配方查询、随机传送等数十项 |
| 网页后台 | **内置 HTTP 服务 + 单页管理面板（中 / EN 双语）**：服务器概览、在线玩家管理（踢人 / 封禁 / 禁言 / 警告 / 治疗 / 改模式）、经济与余额、**网页商城**（用玩家游戏币购物，物品发到游戏邮箱）、市场行情、股市、控制台、功能开关与全服公告 |
| 网页充值 | 可选对接 **WebShopX-Payments**：支付宝 / 微信 / PayPal / MercadoPago 二维码或支付链接，到账后自动加币并写流水 |

- 完整命令表：[`docs/COMMANDS.md`](docs/COMMANDS.md)（328 条）
- 版本变更记录：[`CHANGELOG.md`](CHANGELOG.md)
- 配置说明：[`docs/CONFIG.md`](docs/CONFIG.md)（`config.yml` 全文带注释）
- 早期功能清单（1.6.x 时期）：[`docs/FEATURES-1.6.md`](docs/FEATURES-1.6.md)

## 网页后台

插件内置一个轻量 HTTP 服务（JDK 自带 `HttpServer`，无需额外依赖），启动后即可在浏览器打开管理面板：

```text
http://<服务器IP>:8765/
登录密码：config.yml → web.password（首次启动自动生成随机密码，游戏内 /web status 查看，/web password 重置）
```

- **多语言**：面板右上角「中 / EN」一键切换（中文 / English，设置自动记忆在浏览器）
- **页面**：概览、在线玩家（管理操作）、经济与余额、网页商城、市场行情、股市、网页充值、控制台（命令回显）、设置（功能开关 / 全服公告）
- **网页商城**：用玩家自己的游戏币买入系统商店商品，扣款后在数据库邮箱里生成邮件，玩家进服自动领取或游戏内 `/market mailbox` 领取；离线玩家也可下单
- **网页充值**：在 `plugins/` 放入 [WebShopX-Payments](https://github.com/Prism-Committee/WebShopX-Payments)（`with-backend` 版）并在其配置里填好支付渠道即可自动启用；未安装时网页商城与管理面板照常工作

相关命令与权限：

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/web status` | 查看网页后台地址、密码、支付对接状态 | `auroraplus.web.admin`（默认 OP） |
| `/web password` | 重置登录密码 | 同上 |
| `/web reload` | 重载网页后台配置（含重新检测 WebShopX-Payments） | 同上 |

`config.yml` 的 `web:` 段：`enabled` / `host` / `port`(8765) / `password` / `session-hours`(12) / `shop` / `recharge.enabled` / `recharge.coins-per-yuan`(100 金币 = 1 元) / `recharge.currency`(CNY) / `recharge.min-yuan` / `recharge.max-yuan`。

## 构建

### 方式一：Gradle（推荐）

```bash
git clone https://github.com/AuroraGamesStudio/AuroraPlus.git
cd AuroraPlus
mkdir -p libs      # 可选：放入 PlaceholderAPI.jar / PlayerPoints.jar 以编译这两个软依赖
gradle shadowJar   # 仓库未附带 wrapper，请用本机 Gradle 8.x
# 产物：build/libs/AuroraPlus-1.9.0.jar
```

### 方式二：纯 JDK（不使用 Gradle）

```bash
mkdir -p libs
# 往 libs/ 放入：paper-api-1.21.4.jar、VaultAPI-1.7.jar、
#               sqlite-jdbc-3.47.1.0.jar、mysql-connector-j-8.4.0.jar、h2-2.3.232.jar
JDK=/path/to/jdk-21 ./scripts/build.sh
# 产物：build/AuroraPlus-1.9.0.jar
```

## 依赖

| 插件 | 必需 | 说明 |
| --- | --- | --- |
| Vault | 否 | 有则把内置经济暴露给 Vault，没有照常运行 |
| PlaceholderAPI | 否 | 提供 `%auroraplus_*%` 变量 |
| PlayerPoints | 否 | 点券货币互通 |
| WebShopX-Payments | 否 | 网页充值的支付渠道（微信 / 支付宝 / PayPal / MercadoPago）；没装时网页商城与管理面板照常工作 |

## 网络访问

唯一外联：首次启动时，若小游戏地图目录为空，从 `minigames.map-base-url`（默认 `https://api.catmeowgo.top/maps/`）下载地图包（`maps.json` + 每图一个 zip）。把 `minigames.auto-download` 设为 `false`，或把地址改成本地镜像，即可完全离线。

**没有遥测、没有统计上报、不发送任何服务器或玩家数据。**

## 许可

本项目以 **GNU General Public License v3.0** 发布，许可证全文见 [LICENSE](LICENSE)。

```
AuroraPlus — 极光 Plus
Copyright (C) 2026 AuroraGamesStudio / catmeowgo

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

这意味着：

- **可以**自由使用、修改、在自己的服务器上跑（包括商业服务器），不需要付费
- **可以**分发原始或修改后的版本，但必须保留版权声明，并附带 GPL-3.0 许可证副本与源码获取方式
- **修改版必须以 GPL-3.0 开源**——你可以卖服务、卖整合，但不能把改过的代码闭源后再分发
- 本程序不提供任何担保，详见许可证第 15、16 条

## 相关链接

- 文档站：[catmeowgo/auroraplus-wiki](https://github.com/catmeowgo/auroraplus-wiki)（私有，部署在 Cloudflare Pages）
- 团队：[AuroraGamesStudio](https://github.com/AuroraGamesStudio)
- 插件本体：[AuroraPlusUI](https://github.com/AuroraGamesStudio)（自定义界面，付费发行）
