
## 地图分发方式

Gost 的地图走和小游戏同一套 **地图库**（`minigames.map-base-url`），腐竹不需要手动放世界文件夹：

1. **地图库优先**：`plugins/AuroraPlus/minigames/worlds/` 下任意 `arena.yml` 里 `type: GOST` 的目录会被自动识别，复制成 `gost_map` 加载。
2. **根目录兜底**：若服务端根目录已有 `gost_map/`（自己搭的图），直接用它。
3. **jar 内置兜底**：以上都没有时，释放 jar 内的 `gost/map/gost_map.zip`（dimensions 布局，解压 38 个文件），开箱即用。

三条路径的开关在 `plugins/AuroraPlus/gost/config.yml` 的 `map:` 段：`use-library` / `auto-extract` / `auto-area`。

地图包采用 **dimensions 布局**（`dimensions/minecraft/overworld/region/...`），这是 1.21.2+ 的存档格式。加载时会自动采样中心与四角地表高度算区域上下边界，不依赖世界存档里的 spawn 坐标。
