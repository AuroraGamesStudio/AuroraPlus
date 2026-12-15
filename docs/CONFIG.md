# AuroraPlus 配置说明

下面是 `config.yml` 全文（带中文注释），共 27 个配置段。修改后执行 `/ap reload` 热重载，标注「需重启」的项目除外。

```yaml
# ==========================================================
#  AuroraPlus 极光市场 Plus
#  作者：AuroraGamesStudio
#  文档：https://allay.cc.cd
# ==========================================================

settings:
  # 主界面标题
  gui-title: '&8极光市场 Plus'
  # 默认排序：NEWEST / PRICE_ASC / PRICE_DESC
  default-sort: NEWEST
  # 每位玩家的默认上架上限（可用 auroramarket.limit.N 权限提升）
  max-listings-per-player: 10
  # 上架时长（小时）
  listing-duration-hours: 48
  # 允许的价格区间
  min-price: 1.0
  max-price: 100000000.0
  # 交易税率（0.05 = 5%）
  tax-rate: 0.05
  # 税由谁承担：SELLER（卖家）/ BUYER（买家）/ SPLIT（双方各一半）
  tax-mode: SELLER
  # 点击商品后是否需要进入详情页二次确认
  confirm-purchase: true
  # 是否全服播报成交信息
  announce-sales: false
  # 是否允许上架有耐久损耗的物品
  allow-damaged-items: true
  # 搜索时是否也匹配卖家名
  search-by-seller-name: true
  # 过期检测的间隔（秒）
  expiry-check-interval-seconds: 60
  # 禁止上架的物品
  blocked-materials:
    - BEDROCK
    - BARRIER
    - COMMAND_BLOCK
    - CHAIN_COMMAND_BLOCK
    - REPEATING_COMMAND_BLOCK
    - STRUCTURE_BLOCK
    - STRUCTURE_VOID
    - JIGSAW
    - LIGHT
    - DEBUG_STICK
    - COMMAND_BLOCK_MINECART

database:
  # AUTO：先用 SQLite，原生库加载不了（Android / 精简 JRE）时自动切到纯 Java 的 H2
  # SQLITE：只用 SQLite；H2：只用 H2；MYSQL：只用 MySQL
  type: AUTO
  # SQLite 原生库加载失败时自动改用纯 Java 的 H2（Android / 精简 JRE 必需）
  fallback-to-h2: true
  mysql:
    host: 127.0.0.1
    port: 3306
    database: auroraplus
    username: root
    password: ''
    parameters: 'useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai'

economy:
  # AUTO：Vault / PlayerPoints / 内置三种同时启用（默认货币优先取 default-currency）
  # VAULT：只用 Vault；POINTS：只用 PlayerPoints；INTERNAL：只用内置经济
  provider: AUTO
  # 默认货币：VAULT / POINTS / INTERNAL
  default-currency: INTERNAL
  # 各货币在提示与界面里的符号
  symbols:
    vault: '$'
    points: '点券'
    internal: '⛃'
  internal:
    enabled: true
    # 新玩家初始余额
    starting-balance: 1000.0
    currency-name: 金币
    currency-symbol: '⛃'
  # 交易税率（%），/tax 命令会显示这个值
  tax-percent: 0

stock:
  # 是否启用 /limit 股票限价单
  limit-orders: true
  # 是否开启股市
  enabled: true
  # 股价刷新间隔（秒）
  update-seconds: 60
  # 每只股票保留多少条历史价格（用于走势图）
  history-points: 60
  # 买卖手续费率（0.01 = 1%）
  fee-rate: 0.01
  min-price: 1.0
  max-price: 1000000.0
  # 首次启动自动创建：代码:名称:初始价:波动率:漂移
  defaults:
    - 'AURORA:极光科技:100:0.04:0.001'
    - 'CAT:猫猫矿业:50:0.06:0.0005'
    - 'TOY:玩具工坊:25:0.08:0'
    - 'ICE:冰雪能源:180:0.03:0.0008'
    - 'MOON:月光传媒:75:0.05:-0.0005'

recorder:
  # 是否记录上架、成交、出价、退款等操作，可在 /market transaction 查看
  enabled: true
  # 记录保留天数，0 表示永久保留
  keep-days: 30

sign-shop:
  # 是否启用牌子商店（第一行写 [市场]，第二行单价，第三行数量）
  enabled: true

mailbox:
  # 上线时自动领取可领取的邮件
  auto-claim-on-join: true
  # 每个玩家的邮箱上限
  max-entries-per-player: 100


# ======================================================================
# 金融系统：银行、贷款、信用卡、储蓄卡、彩票、游戏币博彩
# 所有金额均使用服务器默认货币；博彩仅为游戏内虚拟币娱乐。
# ======================================================================
finance:
  enabled: true
  # 后台任务间隔（秒）：存款利息、信用卡利息、贷款逾期、彩票开奖
  task-seconds: 60
  bank:
    # 每个计息周期按存款余额计算的利率
    interest-rate: 0.005
    interest-minutes: 30
  credit:
    base-limit: 1000
    # 信用分每高出 500 分一点，额度增加多少
    score-step: 10
    max-limit: 50000
    interest-rate: 0.02
    interest-minutes: 1440
  loan:
    # 银行贷款上限 = 信用卡额度 × 该倍数
    max-multiplier: 3
    base-rate: 0.08
    term-days: 7
    overdue-penalty: 0.10
    # 逾期多少天后判定为老赖（进入黑名单、冻结信贷）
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


# ======================================================================
# 社交：好友借贷 / 组队 / 私聊
# ======================================================================
friend:
  loan:
    # 好友借款上限
    max-amount: 1000000.0
    # 好友借款利率（0.05 = 5%）
    rate: 0.05
    # 逾期罚息（一次性加收到剩余本金上）
    penalty-rate: 0.20
    # 逾期宽限期（天），超过后标记违约
    grace-days: 3
    # 最长借款期限（天）
    max-days: 30

party:
  # 队伍人数上限
  max-members: 20
  # 邀请有效期（分钟）
  invite-expire-minutes: 10
  gamble:
    # 组队博彩抽水
    house-edge: 0.05
    min-bet: 10.0
    max-bet: 100000.0
    # 下注窗口（秒）
    join-seconds: 30

# ======================================================================
# 圈地（Residence 风格）
# ======================================================================
claims:
  # 默认圈地总上限（方块）
  limit:
    default: 30000
    large: 100000
    huge: 300000
  # 两个角同高度时自动扩展
  auto-expand-down: 10
  auto-expand-up: 30
  # 领地最短边
  min-side: 3

# ======================================================================
# 家园与传送
# ======================================================================
homes:
  default-limit: 3

teleport:
  # 传送读条秒数，0 = 立即传送
  warmup-seconds: 3

# ======================================================================
# 经济快捷指令
# ======================================================================
economy-pay:
  # /pay 转账税率（0 = 不收）
  tax: 0.0


# ==========================================================
#  功能开关（false = 关闭该功能：不注册监听器、子命令不响应）
# ==========================================================
features:
  market: true        # 市场买卖
  auction: true       # 拍卖行
  mailbox: true       # 邮箱
  stock: true         # 股市
  bank: true          # 银行
  loan: true          # 贷款/高利贷
  credit-card: true   # 信用卡
  deposit-card: true  # 储蓄卡
  lottery: true       # 彩票
  gamble: true        # 娱乐场（十种玩法）
  friend: true        # 好友系统
  party: true         # 组队系统
  claim: true         # 领地
  teleport: true      # 传送
  sign-shop: true     # 告示牌商店
  auxiliary: true     # 定时公告 / 礼包 / 计分板 / 进服退服 / 出生点保护
  ops: true           # 自动备份 / 维护模式 / 举报工单
  player-extras: true # 随机传送 / 昵称 / 个人时间天气 / 跳跃
  achievements: true  # 自定义成就
  guild: true         # 公会系统
  economy-log: true   # 经济流水审计
  admin-tools: true   # 禁言 / 警告 / 踢人 / 广播 / 档案 / 清理 / 性能报表 / 规则
  daily: true         # 每日签到
  quick-sell: true    # 物品回收（/worth /sell）
  ban: true           # 封禁系统（/ban /tempban /unban）
  jail: true          # 监狱（/setjail /jail /unjail）
  shop: true          # 系统商店（/shop）
  item-tools: true    # 物品工具（/itemname /glow /condense 等）
  auth: true          # 登录注册（/register /login，不用再装 AuthMe）
  lock: true          # 箱子锁（/lock /unlock /locklist）
  player-panel: true  # 玩家管理面板（/players）
  worlds: true        # 多世界管理（/world）
  whitelist: true     # 白名单界面（/wl）
  auto-restart: true  # 自动重启（/autorestart）
  minigames: true     # 内置 50 张小游戏（/mg）

# ==========================================================
#  国库与公会
# ==========================================================
treasury:
  # 市场税与 /pay 税是否汇入国库
  enabled: true

guild:
  enabled: true
  # 建会花费（从玩家余额扣，0 = 免费）
  create-cost: 0.0
  # 公会名最长
  max-name-length: 16

# ==========================================================
#  自定义成就
# ==========================================================
achievements:
  enabled: true
  # 多久检查一次（tick），20 tick = 1 秒
  check-ticks: 100
  list:
    first-1000:
      name: 小有积蓄
      type: balance
      value: 1000
      reward: 100
      message: '&6成就达成：&f小有积蓄 &7（余额达到 1000）'
    play-1h:
      name: 初来乍到
      type: playtime
      value: 1
      reward: 50
      message: '&6成就达成：&f初来乍到 &7（在线满 1 小时）'
    level-30:
      name: 老练冒险者
      type: level
      value: 30
      reward: 200
      message: '&6成就达成：&f老练冒险者 &7（等级达到 30）'

# ==========================================================
#  腐竹运维工具
# ==========================================================
ops:
  maintenance:
    enabled: false
    kick-message: '&c服务器正在维护，请稍后再来。'
    whitelist: []

  backup:
    # 多少小时备份一次，0 = 只保留 /backup 手动触发
    interval-hours: 6
    keep: 5
    directory: backups
    worlds:
      - world
      - world_nether
      - world_the_end
    include-plugin-data: true

  report:
    cooldown-seconds: 60

  rtp:
    radius: 3000
    cooldown-seconds: 60

  nick:
    max-length: 16

  # 警告累计到多少条自动踢出，0 = 只记录不踢
  warn:
    kick-at: 3
  # 清理掉落物时顺带清理箭和掉落经验
  clearlag:
    remove-arrows: true
    remove-orbs: true
  # /helpop 求助通道
  helpop:
    enabled: true

# ==========================================================
#  CMI 风格辅助功能
# ==========================================================
auxiliary:
  # 定时公告：interval-seconds 为 0 时不启用
  announcer:
    interval-seconds: 300
    random: true
    prefix: '&8[&b公告&8] &f'
    messages:
      - '&b欢迎来到本服，交易请使用 &f/market&b。'
      - '&b想快速赚钱？试试 &f/stock&b 和 &f/lottery&b。'
      - '&7有问题可以联系在线管理员：&f/staff&7。'

  # 侧边栏计分板
  scoreboard:
    enabled: true
    interval-ticks: 100
    title: '&b&l服务器'
    lines:
      - '&7玩家：&f{player}'
      - '&7在线：&f{online}&7/&f{max}'
      - '&7余额：&a{money}'
      - '&7世界：&f{world}'
      - '&7延迟：&f{ping}ms'

  # 进服 / 退服消息（启用后覆盖原版消息）
  join-quit:
    enabled: false
    join: '&a+ &f{player}'
    first-join: '&e★ &f{player} &7第一次来到本服'
    quit: '&c- &f{player}'

  # 出生点保护半径（方块），0 = 关闭；OP 与 auroraplus.spawnprotect.bypass 可绕过
  spawn-protection:
    radius: 16.0

  # 礼包：/kit <名字>
  kits:
    starter:
      cooldown-seconds: 86400
      permission: ''
      items:
        - 'BREAD:16'
        - 'STONE_SWORD:1'
        - 'STONE_PICKAXE:1'
        - 'OAK_LOG:8'
    vip:
      cooldown-seconds: 43200
      permission: auroraplus.kit.vip
      items:
        - 'DIAMOND:4'
        - 'GOLDEN_APPLE:2'
        - 'EXPERIENCE_BOTTLE:16'

# ==========================================================
#  每日签到
# ==========================================================
daily:
  enabled: true
  # 基础奖励
  base-reward: 500
  # 连签每多一天的追加奖励
  streak-bonus: 100
  # 追加奖励封顶
  max-bonus: 1000
  # 连签满 7 天全服播报
  broadcast: true

# ==========================================================
#  物品回收（/worth /sell）
# ==========================================================
worth:
  # 出售扣税，0.05 = 5%
  tax: 0.05
  # 配置里没有的物品按这个价收，0 = 不收
  default-price: 0
  # 单价表，键名就是物品 ID（不区分大小写）
  prices:
    cobblestone: 1.0
    oak_log: 4.0
    iron_ingot: 12.0
    gold_ingot: 20.0
    diamond: 80.0
    emerald: 70.0
    netherite_ingot: 400.0

# ==========================================================
#  服务器规则（/rules）
# ==========================================================
rules:
  lines:
    - '禁止刷屏、辱骂、人身攻击'
    - '禁止使用任何作弊客户端或外挂'
    - '禁止利用漏洞刷钱刷物品，发现请 /report'
    - '交易纠纷请保留截图，联系管理员处理'

# ==========================================================
#  监狱
# ==========================================================
jail:
  enabled: true
  # 越界多少格会被拉回
  radius: 8.0
  # 监狱点由 /setjail 自动写入，一般不用手改
  location: ''

# ==========================================================
#  系统商店
# ==========================================================
shop:
  enabled: true
  categories:
    blocks:
      name: '&a方块建材'
      icon: GRASS_BLOCK
      items:
        COBBLESTONE:
          buy: 2.0
          sell: 1.0
        STONE:
          buy: 3.0
          sell: 1.5
        OAK_LOG:
          buy: 6.0
          sell: 4.0
        GLASS:
          buy: 4.0
          sell: 2.0
        SAND:
          buy: 3.0
          sell: 1.5
    food:
      name: '&6食物'
      icon: BREAD
      items:
        BREAD:
          buy: 10.0
          sell: 6.0
        COOKED_BEEF:
          buy: 14.0
          sell: 8.0
        APPLE:
          buy: 8.0
          sell: 4.0
        CARROT:
          buy: 4.0
          sell: 2.0
    resources:
      name: '&b资源'
      icon: IRON_INGOT
      items:
        COAL:
          buy: 12.0
          sell: 6.0
        IRON_INGOT:
          buy: 24.0
          sell: 12.0
        GOLD_INGOT:
          buy: 40.0
          sell: 20.0
        DIAMOND:
          buy: 160.0
          sell: 80.0
        EMERALD:
          buy: 140.0
          sell: 70.0
        REDSTONE:
          buy: 8.0
          sell: 4.0
    tools:
      name: '&d工具'
      icon: DIAMOND_PICKAXE
      items:
        STONE_SWORD:
          buy: 30.0
          sell: 10.0
        IRON_SWORD:
          buy: 90.0
          sell: 40.0
        IRON_PICKAXE:
          buy: 100.0
          sell: 45.0
        DIAMOND_PICKAXE:
          buy: 400.0
          sell: 180.0
        SHIELD:
          buy: 60.0
          sell: 25.0


# ==========================================================
#  登录注册（替代 AuthMe）
# ==========================================================
auth:
  enabled: true
  # 密码最短长度
  min-password: 6
  # 进服后多少秒没登录就踢下线（0 = 不踢）
  timeout-seconds: 90
  kick-on-timeout: true
  # 密码连续输错几次就锁定
  max-attempts: 5
  # 锁定时长（分钟）
  lock-minutes: 10
  # 同一个 IP 在多少分钟内重进自动登录（0 = 关闭自动登录）
  auto-login-ip: true
  session-minutes: 30
  # 登录/注册时弹大标题
  title: true

# ==========================================================
#  自动重启
# ==========================================================
auto-restart:
  # 每隔多少分钟自动重启，0 = 关闭（也可以用 /autorestart 界面改）
  minutes: 0
  # 到点执行的指令，留空 = 直接关服（交给面板/脚本再拉起）
  command: 'restart'


# ==========================================================
#  内置小游戏（/mg）
# ==========================================================
minigames:
  enabled: true
  # 地图库地址（maps.json + 每张图一个 zip），改这里就能换成自己的镜像
  map-base-url: 'https://api.catmeowgo.top/maps/'
  # 启动时地图目录为空就自动同步官网地图库
  auto-download: true
  # 人数够了之后的倒计时（秒）
  countdown-seconds: 15
  # 一局最长时间（秒），超时按血量/进度判定
  round-seconds: 300
  # 赢家奖励 / 参与奖励（金币）
  reward-win: 500.0
  reward-play: 50.0


# ==========================================================
#  服务器细节增强（50 项里的"自动生效"部分）
#  想关哪个就把 true 改成 false
# ==========================================================
extra:
  # 进服欢迎标题
  welcome-title: '&b&l欢迎来到服务器'
  welcome-subtitle: '&7当前在线 &f%online% &7人'
  # 进服 / 换世界后 5 秒摔落保护
  fall-protect-join: true
  # 摔落伤害倍率（1.0 = 原版，0.5 = 减半）
  fall-damage-scale: 1.0
  # 水下自动补气（避免新手淹死）
  water-breath: true
  # 经验球自动吸向最近的玩家
  exp-attract: true
  # 死亡广播（带坐标）
  death-message: true
  # 退服提示
  quit-message: true
  # 聊天最小间隔（毫秒），0 = 关闭防刷屏
  chat-interval-ms: 800
  # 命令最小间隔（毫秒），0 = 关闭命令冷却
  command-interval-ms: 300


# ==========================================================
#  100 项扩展功能（任务/工资/投资/彩票 等数值都能改）
# ==========================================================
features100:
  # 每日任务奖励（金币）
  quest-reward: 300
  # 工资：基础 + 每级加成（每 30 分钟一次）
  salary-base: 20
  salary-per-level: 5
  # 投资每分钟回报率（0.03 = 3%）
  invest-rate: 0.03
  # 贷款每分钟利息（0.01 = 1%）
  loan-rate: 0.01
  # 彩票：单价 / 奖池
  lottery-price: 100
  lottery-pool: 5000
  # 老虎机 / 21 点 / 抛硬币的默认下注
  default-bet: 50


```
