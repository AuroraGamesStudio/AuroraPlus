
## 地图分发方式

Gost 的地图走和小游戏同一套 **地图库**（`minigames.map-base-url`），腐竹不需要手动放世界文件夹：

1. **地图库优先**：`plugins/AuroraPlus/minigames/worlds/` 下任意 `arena.yml` 里 `type: GOST` 的目录会被自动识别，复制成 `gost_map` 加载。
2. **根目录兜底**：若服务端根目录已有 `gost_map/`（自己搭的图），直接用它。
3. **jar 内置兜底**：以上都没有时，释放 jar 内的 `gost/map/gost_map.zip`（dimensions 布局，解压 38 个文件），开箱即用。

三条路径的开关在 `plugins/AuroraPlus/gost/config.yml` 的 `map:` 段：`use-library` / `auto-extract` / `auto-area`。

地图包采用 **dimensions 布局**（`dimensions/minecraft/overworld/region/...`），这是 1.21.2+ 的存档格式。加载时会自动采样中心与四角地表高度算区域上下边界，不依赖世界存档里的 spawn 坐标。

## 版本适配说明

Mojang 从 2026 年起把 Java 版版本号改为年份命名（`26.1` / `26.2` / `26.3` …），
Paper 26.x 的 `Bukkit.getBukkitVersion()` 返回形如 `26.3.build.277-stable`。
统一由 `com.aurora.studio.plus.util.Versions` 折算成可比较的整数：

| 原始版本串 | 版本码 |
| --- | --- |
| `1.21.11-R0.1-SNAPSHOT` | 12111 |
| `26.3.build.277-stable` | 260577 |

内置地图由 **1.21.11** 生成（区块 DataVersion 4790）。低于 1.21.11 的服务端加载会抛
`Server attempted to load chunk saved with newer version of minecraft` 并硬崩主线程，
因此 `extractBundledMap` 在低版本上直接跳过，只打提示，由腐竹自备地图。
