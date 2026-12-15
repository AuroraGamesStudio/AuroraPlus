# AuroraPlus 极光市场 Plus

一个从零手写的 Minecraft 综合服务器插件：市场、金融、社交、组队、圈地与日常传送，包名 `com.aurora.studio.plus`，适用于 Paper / Purpur 1.21.x。
功能对标常见的「全球市场」类插件（上架、浏览、搜索、购买、邮箱、统计、拍卖、股市），但**全部代码为独立实现**，不包含任何第三方市场插件的代码或资源。

- 插件名：AuroraPlus
- 版本：1.6.2
- 主类：`com.aurora.studio.plus.AuroraPlusPlugin`
- 适配：Paper / Purpur 1.21.4（Java 21），使用 Bukkit 标准 API，1.20.5+ 理论可用
- 依赖：Vault / PlayerPoints / PlaceholderAPI（均为可选软依赖），SQLite / MySQL（内置驱动）
- 自定义界面：需另装付费插件 AuroraPlusUI + ArcMenu

---

## 一、功能清单

### 交易市场（一口价）
- `/market` 打开市场主界面，28 格商品网格分页浏览
- 八个分类：全部、建筑方块、工具器械、战斗装备、食物饮品、酿造药水、红石机械、杂项物品
- 点击商品进入详情页二次确认，显示单价、总价、税率、卖家、剩余时间
- 支持部分上架（`/market sell <总价> <数量>`），整栈或拆分出售
- 自动分类：按物品类型推断，无需维护物品表
- 余额不足 / 自己商品会在物品说明里直接标红提示

### 拍卖行
- `/market auction <起拍价> [一口价]` 把主手物品送上拍卖
- 最低加价按比例计算（默认 5%），出价金额实时冻结
- 被超越自动退款到邮箱，卖家可随时下架并退款
- 「一口价」立即成交，当前领先者同步退款
- 拍卖最后 60 秒内出价自动延时（可关闭），防狙击
- 到期后自动结算：有出价则成交、无出价则退回

### 邮箱
- 售出货款、下架返还、过期退回、拍卖退款统一进邮箱
- 图形化领取，支持一键领取（放不进背包的物品会保留在邮箱）
- 上线自动领取可在配置里开关

### 经济
- 优先接入 Vault（Essentials、CMI、PlayerPoints 桥接等）
- 没有 Vault 时使用内置经济：`am_balances` 表存余额，初始 1000，支持 `/market pay` 转账
- 税率三档：卖家承担 / 买家承担 / 双方各半

### 多货币
- 同时支持 Vault、PlayerPoints、内置经济三种货币，配置里选默认货币
- 上架时可用后缀指定货币：`/market sell 100$`、`/market sell 100点券`、`/market sell 100`
- 每条挂单、每封邮件都记录自己的货币，展示时自动换成对应符号
- 三种货币的符号可在 `economy.symbols` 里改

### 交易记录
- 上架、成交、出价、一口价、退款、领取、转账都会写进 `am_records`
- `/market transaction` 查看自己的最近记录，`/market admin records <玩家>` 看别人的
- 记录可在配置里关闭，并按天数自动清理

### 商家档案
- `/market profile [玩家]` 打开档案界面：在售、售出笔数、购买笔数、售出总额、购买总额、入驻时间
- 可直接跳转到该玩家的交易记录

### 牌子商店
- 手持物品在牌子上写 `[市场]` / `单价` / `数量`，右键牌子即可购买
- 库存、价格、售罄状态实时刷新；左键（主人或管理员）下架，剩余库存退回邮箱
- 支持 `/market signshop` 查看自己所有牌子商店

### 批量操作
- `/market sellinventory <单价>` 一键把背包里的物品全部上架
- `/market buyinventory <玩家>` 一键收购某位玩家全部在售商品

### PlaceholderAPI
- `%auroramarket_balance%`、`%auroramarket_listings%`、`%auroramarket_mailbox%`
- `%auroramarket_sold%`、`%auroramarket_bought%`、`%auroramarket_revenue%`、`%auroramarket_spent%`
- 按货币取余额：`%auroramarket_balance_vault%`、`%auroramarket_balance_points%`、`%auroramarket_balance_internal%`，加 `_raw` 取原始数字
- `%auroramarket_points%` / `%auroramarket_money%` 为点券 / 默认货币余额别名
- `%auroramarket_limit%`、`%auroramarket_currency%`、`%auroramarket_active%`

### 其他
- 全 GUI 操作，界面为「黑色边框 + 7×4 网格 + 底部功能条」，商品说明使用 `▶ 标签: 值` 条目式排版
- SQLite 默认开箱即用，可切 MySQL；旧数据库启动时自动补列迁移
- 上架上限支持权限提升（`auroramarket.limit.N`）
- 管理员：reload / 强制下架 / 改余额 / 清理历史 / 查看概况
- 所有提示文本集中在 `messages.yml`，前缀、颜色可改

---

### 股市（1.2.0 新增）

- 虚拟股票交易所，用默认货币低买高卖赚差价
- 股价每 `stock.update-seconds` 秒按随机游走 + 均值回归刷新，写入历史并按点数裁剪
- 支持买入/卖出、加权平均成本、持仓盈亏、ASCII 走势图、交易记录
- 交易手续费 `stock.fee-rate`（默认 1%），买卖双向收取
- 默认上市 5 支股票：AURORA / CAT / TOY / ICE / MOON

### 金融系统（1.3.0 新增）

- **银行储蓄**：`/market bank deposit|withdraw|balance`，存款按周期计息；GUI 银行页可直接存取
- **储蓄卡**：卡号自动生成，支持 `/market debit deposit|withdraw` 与 GUI 存取
- **信用卡**：按信用分给额度，可取现、还款，按日计息；额度随信用分动态调整
- **银行贷款**：额度 = 信用卡额度 × 倍数，利率随信用分浮动，支持部分/全额还款
- **玩家借贷**：发布借款需求，其他玩家放款；还款直接回到放款人钱包
- **贷款团队**：玩家可创建「普通贷款团队」或「高利贷团队」，成员共同注资，团队资金池放款，还款回资金池；队长可在无未结清贷款时提取
- **逾期与老赖惩罚**：到期未还先转 `OVERDUE`，按日罚息并扣信用分；超过宽限期强制从钱包、储蓄卡扣款，仍不足则标记 `DEFAULTED`、列入黑名单，禁止新贷款/取现/加入团队，并全服广播；还清后自动解除
- **彩票**：三位数彩票，按期开奖，奖池按 60% / 10% / 5% 分配一、二、三等奖，未中奖部分滚存
- **游戏博彩**：10 种纯虚拟币玩法（猜硬币、猜大小、猜单双、轮盘、幸运数字、骰子、老虎机、幸运21点、石头剪刀布、高低猜），全部带「现实中禁止赌博」提示
- **金融 GUI**：主菜单 50 槽进入金融中心，银行/贷款/借贷/信用卡/储蓄卡/彩票/博彩/贷款团队独立页面
- **占位符**：`%auroramarket_bank_balance%`、`%auroramarket_credit_debt%`、`%auroramarket_credit_limit%`、`%auroramarket_credit_score%`、`%auroramarket_loan_remaining%`、`%auroramarket_lottery_pot%`

## 二、命令与权限

### 金融命令

| 命令 | 说明 |
| --- | --- |
| `/market finance` | 打开金融中心 |
| `/market bank deposit\|withdraw\|balance [金额]` | 银行储蓄 |
| `/market credit info\|cash\|repay [金额]` | 信用卡 |
| `/market debit deposit\|withdraw <金额>` | 储蓄卡 |
| `/market loan list\|borrow\|repay <金额>` | 银行贷款 |
| `/market lend list\|create\|fund\|repay ...` | 玩家借贷 |
| `/market lottery buy\|tickets\|info [数量]` | 彩票 |
| `/market gamble list\|<玩法> <金额> [选项]` | 游戏博彩 |
| `/market team list\|create\|join\|deposit\|withdraw\|borrow\|loans\|info ...` | 贷款团队 |

### 股市命令

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/market stock` | 打开股市界面 | `auroramarket.stock` |
| `/market stock buy <代码> <股数>` | 买入 | `auroramarket.stock` |
| `/market stock sell <代码> <股数>` | 卖出 | `auroramarket.stock` |
| `/market stock info <代码>` | 查看行情 | `auroramarket.stock` |
| `/market stock portfolio` | 我的持仓 | `auroramarket.stock` |
| `/market stock admin create <代码> <名称> <价格> [波动率] [漂移]` | 新建股票 | `auroramarket.admin` |
| `/market stock admin delete <代码>` | 删除股票 | `auroramarket.admin` |
| `/market stock admin setprice <代码> <价格>` | 改价 | `auroramarket.admin` |
| `/market stock admin list` | 列出全部股票 | `auroramarket.admin` |

| 命令 | 说明 |
| --- | --- |
| `/market` | 打开市场主界面 |
| `/market sell <总价> [数量]` | 上架主手物品 |
| `/market auction <起拍价> [一口价]` | 发起拍卖（不带参数则打开拍卖行） |
| `/market bid <编号> <金额>` | 对拍品出价 |
| `/market buy <编号>` | 按编号直接购买 |
| `/market search [关键词]` | 搜索（不带参数则进入聊天输入模式） |
| `/market my` | 我的货架 |
| `/market mailbox [claim]` | 邮箱 / 一键领取 |
| `/market stats` | 我的交易统计 |
| `/market profile [玩家]` | 商家档案界面 |
| `/market transaction` | 我的交易记录 |
| `/market sellinventory <单价>` | 一键上架背包物品 |
| `/market buyinventory <玩家>` | 一键收购其全部在售商品 |
| `/market signshop` | 我的牌子商店 |
| `/market balance` | 查询余额 |
| `/market pay <玩家> <金额>` | 转账（仅内置经济） |
| `/market admin reload\|remove\|balance\|purge\|records\|info` | 管理命令 |

别名：`/am`、`/auroramarket`、`/marketplus`

| 权限 | 默认 | 说明 |
| --- | --- | --- |
| `auroramarket.use` | true | 打开市场 |
| `auroramarket.sell` | true | 上架 / 拍卖 |
| `auroramarket.buy` | true | 购买 / 出价 |
| `auroramarket.admin` | op | 管理命令 |
| `auroramarket.limit.N` | false | 把上架上限提升到 N 件（取最大值） |

---

### 金融配置

```yaml
finance:
  enabled: true
  task-seconds: 30
  bank:
    interest-rate: 0.005
    interest-minutes: 30
  credit:
    base-limit: 1000
    score-step: 10
    max-limit: 50000
    interest-rate: 0.02
    interest-minutes: 1440
  loan:
    max-multiplier: 3
    base-rate: 0.08
    term-days: 7
    overdue-penalty: 0.10
    grace-days: 3
  team:
    max-members: 20
    max-teams-per-player: 3
    max-loan: 1000000
  lottery:
    ticket-price: 100
    draw-minutes: 10
  gamble:
    enabled: true
    min-bet: 10
    max-bet: 10000
```

### 股市配置

```yaml
stock:
  enabled: true
  update-seconds: 60
  history-points: 60
  fee-rate: 0.01
  min-price: 1.0
  max-price: 100000.0
  defaults:
    - "AURORA:极光科技:100:0.04:0.001"
```

## 三、界面结构

```
┌─────────────────────────────────────────────┐
│ ■ ■ ■ ■ 标题 ■ ■ ■ ■                        │  第 1 行：边框 + 概览
│ ■ □ □ □ □ □ □ □ ■                           │
│ ■ □ 商品 商品 商品 商品 商品 商品 商品 □ ■   │  第 2-5 行：7×4 商品网格
│ ■ □ ...                                     │
│ ■ □ ...                                     │
│ ■ 上一页 搜索 货架 返回 页码 下一页 邮箱 排序 关闭 ■ │  第 6 行：功能条
└─────────────────────────────────────────────┘
```

- 商品格：`0..27` 映射到槽位 `10-16 / 19-25 / 28-34 / 37-43`
- 底部固定：`45` 上一页、`46` 搜索、`47` 我的货架、`48` 返回、`49` 页码、`50` 下一页、`53` 关闭
- 各页在 `51 / 52` 放自己的功能键（邮箱、排序、跳蚤市场、一键领取等）

---

## 四、配置文件

`config.yml` 主要项：

```yaml
settings:
  gui-title: '&8极光全球市场'
  default-sort: NEWEST        # NEWEST / PRICE_ASC / PRICE_DESC
  max-listings-per-player: 10
  listing-duration-hours: 48
  min-price: 1.0
  max-price: 100000000.0
  tax-rate: 0.05
  tax-mode: SELLER            # SELLER / BUYER / SPLIT
  confirm-purchase: true
  blocked-materials: [BEDROCK, BARRIER, ...]
auction:
  duration-hours: 24
  min-increment-percent: 5.0
  extend-seconds: 60
database:
  type: SQLITE                # SQLITE / MYSQL
  mysql: { host, port, database, username, password, parameters }
economy:
  provider: AUTO              # AUTO / VAULT / POINTS / INTERNAL
  default-currency: INTERNAL  # VAULT / POINTS / INTERNAL
  symbols: { vault: '$', points: '点券', internal: '⛃' }
  internal:
    enabled: true
    starting-balance: 1000.0
    currency-name: 金币
    currency-symbol: '⛃'
recorder:
  enabled: true
  keep-days: 30
sign-shop:
  enabled: true
mailbox:
  auto-claim-on-join: true
```

`messages.yml` 里是全部提示文本，支持 `&` 颜色码与 `{placeholder}` 占位符。

---

## 五、数据表

| 表 | 用途 |
| --- | --- |
| `am_listings` | 挂单（含 `mode` 区分一口价 / 拍卖，`bid`、`bidder_*`、`buyout` 拍卖字段） |
| `am_mailbox` | 邮箱（`ITEM` 存物品 Base64，`MONEY` 存金额） |
| `am_balances` | 内置经济余额 |
| `am_records` | 操作记录（类型、操作者、对象、物品、金额、货币、时间） |
| `am_signshops` | 牌子商店（世界坐标、主人、物品、库存、单价、货币） |
| `am_bank_accounts` | 银行账户（储蓄、信用卡额度/欠款、信用分、卡号、黑名单） |
| `am_loans` | 银行贷款 / 玩家借贷 / 团队贷款（`team_id`、`overdue_at`） |
| `am_loan_requests` | 玩家借款需求 |
| `am_loan_teams` | 贷款团队（类型、队长、资金池、利率、期限、罚息、信用要求） |
| `am_loan_team_members` | 团队成员 |
| `am_lottery_rounds` | 彩票期号与奖池 |
| `am_lottery_tickets` | 彩票投注 |

`am_listings` 与 `am_mailbox` 均带 `currency` 列区分货币。

首次启动自动建表；从旧版本升级时自动 `ALTER TABLE` 补齐拍卖列、货币列与金融列。

MySQL 说明：物品 NBT 的 Base64 列使用 `MEDIUMTEXT`（16MB），避免装满潜影盒的物品超过 MySQL `TEXT` 的 64KB 上限；旧库启动时自动 `MODIFY COLUMN` 扩容。

---

## 六、编译

```bash
# 需要 JDK 21
./gradlew shadowJar
# 产物：build/libs/AuroraMarket-1.1.0.jar
```

没有 Gradle 时也可以直接 javac：

```bash
javac -encoding UTF-8 --release 21 \
      -cp "paper-api.jar:VaultAPI.jar" \
      -d out $(find src/main/java -name "*.java")
cp -r src/main/resources/* out/
jar --create --file AuroraMarket.jar -C out .
```

---

## 1.6.2 变更

- 数据库 `type` 新增 `AUTO`：先试 SQLite，原生库加载失败（Android / 精简 JRE 的 noexec 外部存储）时自动切到纯 Java 的 **H2**，数据存 `plugins/AuroraPlus/market.mv.db`，表结构与功能完全一致
- 关掉 H2 的 trace 文件，不再往数据目录里堆 `market.trace.db`
- 即使手写 `type: SQLITE` 也会回退（`database.fallback-to-h2` 默认 true）

## 1.6.1 变更

- 监听到 `ServiceRegisterEvent` / `ServiceUnregisterEvent`：付费界面插件异步校验完卡密再注册桥时，本体也能立刻接手（此前要等重载才生效）
- 与 `AuroraPlusUI 1.1.0`（卡密版）配套

## 七、已验证

在 Paper 1.21.4（build 232）+ JDK 21 实机验证：

- 插件正常加载，SQLite 自动建库，无报错
- 上架 → 浏览 → 详情 → 购买 → 扣税 → 邮箱领取 全链路通过
- 拍卖：出价、被超越退款、一口价、领先者退款、卖家货款 全部通过
- 旧库升级自动补列通过
- 1.2.0 股市：建表、默认股票、行情刷新、买卖扣款/到账、手续费、持仓均价、走势图、GUI 与命令全部实机通过
- 1.3.0 MySQL：MariaDB 10.11.20 实机验证，建表、自动补列、扩容 TEXT→MEDIUMTEXT、银行/信用卡/贷款/团队/违约黑名单/市场买卖/邮箱/记录/股票/彩票/PAPI 全部通过，运行期 0 ERROR
- 1.3.0 金融：银行存取/利息、信用卡取现/还款/利息、银行贷款、玩家借贷、储蓄卡、彩票开奖与滚存、10 种博彩、贷款团队、逾期罚息、强制扣款、黑名单与还清解除，命令链与 GUI 全部实机通过；全新 SQLite 库建表通过

> 说明：本项目是独立实现，功能设计参考了同类市场插件的公开功能与界面形态，未使用其源码、类文件或语言资源。

---

## 七、实测环境

- Paper 1.21.4（build 232）+ Java 21
- Vault 1.7.3 + 测试经济提供者：上架 `$100`、买家扣 `$100`、卖家邮箱 `$95`，领取后余额正确
- PlayerPoints 3.3.2：`50点券` 上架、买家 500→450、卖家到账 48（47.5 四舍五入）
- 内置经济：`30⛃` 上架，只扣内置余额，不影响 Vault 余额
- PlaceholderAPI 2.11.6：`%auroramarket_balance%`、`%auroramarket_balance_points%` 等全部解析正常
- 牌子商店 `$10`：买家扣款、卖家邮箱到账，货币互不串

## 八、1.21.11 加载失败的处理

插件已内建 `paperweight-mappings-namespace: mojang` 清单声明，Paper/Purpur 1.21.x 会跳过插件重映射，直接用 jar 内的 `plugin.yml` 加载（不需要 `.paper-remapped`）。

若服务端日志出现 `Directory 'plugins\.paper-remapped\AuroraMarket-1.3.0.jar' does not contain a paper-plugin.yml or plugin.yml`，说明该目录下残留了同名文件夹或半成品文件：

1. 关服
2. 删除整个 `plugins\.paper-remapped` 文件夹（可整目录删，服务端会自动重建其他插件所需内容）
3. 把 `AuroraMarket-1.3.0.jar` 重新放入 `plugins\`
4. 开服

另一条路是放行 `plugins` 目录并排除杀软实时扫描——重映射写出失败通常是被文件锁占用。


---

## 九、1.4.0 新增：社交 / 组队 / 圈地 / 日常功能

> 插件改名为 **AuroraPlus**，包名 `com.aurora.studio.plus`。首次启动会自动把旧的 `plugins/AuroraMarket/market.db` 与 `config.yml` 迁移到 `plugins/AuroraPlus/`，余额、贷款、股票持仓都保留。

### 好友与好友借贷
- `/friend` 打开好友界面（玩家头颅列表、申请、借款记录、详情）
- `/friend add <玩家>` 申请加好友，对方 `/friend accept <玩家>` 通过；双方同时申请会直接成为好友
- 只有好友之间能借钱：`/friend loan <好友> <金额> <天数>`
- 好友在界面或 `/friend approve <编号>` 放款，钱立刻到账，生成借据（默认 5% 利息）
- `/friend repay <编号> [金额]` 还款；到期不还自动进入逾期：
  - 剩余应还 +20% 罚息，信用分 -15
  - 超过 3 天宽限期标记「违约」，信用分再 -40，还清前禁止再借
  - 出借人可用 `/friend seize <编号>` 从对方钱包强制扣款

### 组队
- `/party create <名字>` 建队（2~16 字，全服唯一），`/party invite`、`/party accept`、`/party leave`、`/party kick`、`/party disband`
- `/party chat <消息>` 队伍频道；`/party info` 查看成员、人数、进行中的博彩
- 组队博彩：队长 `/party gamble <玩法> <下注>` 后自动下注，队员 30 秒内 `/party bet` 参与，赢家通吃（抽水 5%）
  - 10 种玩法：dice 骰子王、roulette 轮盘赌、coin 猜硬币、slots 老虎机、blackjack 二十一点、baccarat 百家乐、wheel 幸运转盘、horse 赛马、poker 德州扑克、crash 崩盘挑战
  - 参与者不足 2 人自动全额退款；**仅游戏内虚拟币娱乐，现实赌博违法**
- 组队买股：`/party stock buy|sell <代码> <数量>`，全队在线成员同时按同数量买卖，各扣各的钱、各自持仓

### 私聊
- `/msg <玩家> <消息>`，`/reply <消息>` 快捷回复；提示对方是否在线，带提示音

### 圈地（Residence 风格）
- `/claim wand` 领金铲子：左键方块 = 角1，右键方块 = 角2
- `/claim create <名字>` 建立立方体领地；两角同高度时自动上扩 30 格、下扩 10 格
- 默认额度 3 万方块（权限 `auroraplus.claim.large` 10 万 / `huge` 30 万），领地互不重叠、每边至少 3 格
- `/claim list|info|delete`、`/claim trust <领地> <玩家>`、`/claim untrust`
- 旗帜：`pvp`、`explosion`、`fire`、`use`（外人用按钮/门）、`container`（外人开箱子）、`enter`（允许外人进入）
- 保护范围：方块破坏/放置、桶、容器、展示框/盔甲架、PvP、爆炸、火焰蔓延、活塞推动、领地进入提示
- `/claim tp <名字>` 传送到自己或被信任的领地

### 日常快捷功能
- `/money`：钱包总览（现金、储蓄卡、信用卡欠款/额度/信用分、好友欠款），`/money pay`、`/money top`
- `/pay <玩家> <金额>` 转账（可配置税率）
- `/sethome <名字>`、`/home [名字]`、`/delhome`、`/homes`，默认 3 个家（权限 `auroraplus.homes.5/8`）
- `/tpa <玩家>`、`/tpahere <玩家>`、`/tpaccept`、`/tpdeny`，60 秒有效
- 传送带 3 秒读条，移动/受伤会打断

### 数据表（MySQL 同样验证）
`ap_friends`、`ap_friend_requests`、`ap_friend_borrow_requests`、`ap_friend_loans`、`ap_parties`、`ap_party_members`、`ap_party_invites`、`ap_claims`、`ap_claim_members`、`ap_homes`

### 权限
`auroraplus.friend`、`auroraplus.party`、`auroraplus.msg`、`auroraplus.claim`、`auroraplus.home`、`auroraplus.money`（默认全部开启）；`auroraplus.admin`、`auroraplus.claim.admin`（默认 OP）

---

## 十、1.6.0：免费版与付费界面插件拆分

从 1.6.0 开始，`AuroraPlus` 本体是**免费版**，只提供箱子界面，不再内置 ArcMenu 相关代码与配置。

自定义界面由单独的付费插件 **AuroraPlusUI** 提供：

- `AuroraPlusUI-1.0.0.jar` 依赖 `AuroraPlus` 与 `ArcMenu`
- 它向 Bukkit `ServicesManager` 注册 `AuroraPlusUiBridge`
- 本体检测到桥后，把 `/market` 与 `/market finance` 交给自定义界面
- 没装 AuroraPlusUI、没装 ArcMenu、或菜单打开失败时，本体自动继续使用箱子界面
- 两个插件可以分开销售：免费包只发 `AuroraPlus-1.6.0.jar`，付费包发 `AuroraPlusUI-1.0.0.jar`

详细安装与配置见 `AuroraPlusUI` 工程内的 README。
