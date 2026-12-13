<div align="center">

<p align="center"><img src="https://cdn.modrinth.com/data/cached_images/793bef423b4ce9cf491985de4a0f0b020c715d6d_0.webp" alt="EssentialCraft 5 Unofficial" width="800"></p>

# EssentialCraft 5 Unofficial | 源质魔法5非官方版

[![MC Version](https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1-brightgreen?style=for-the-badge&logo=minecraft)](https://minecraft.net)
![Loaders](https://img.shields.io/badge/Forge%20%7C%20NeoForge%20%7C%20Fabric-orange?style=for-the-badge)
[![License](https://img.shields.io/badge/License-CC%20BY--SA%204.0-lightgrey?style=for-the-badge)](LICENSE)

[![GitHub](https://img.shields.io/badge/GitHub-Roinflam-181717?style=for-the-badge&logo=github)](https://github.com/Roinflam)
[![Bilibili](https://img.shields.io/badge/Bilibili-@Roinflam-00A1D6?style=for-the-badge&logo=bilibili)](https://space.bilibili.com/285030707/)

Download: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/essentialcraft-5-unofficial) · [Modrinth](https://modrinth.com/mod/essentialcraft5unofficial)

</div>

<details open>
<summary><h2>English</h2></summary>

**EssentialCraft 5 Unofficial** is a port of [EssentialCraft 4 Unofficial](https://github.com/TheLMiffy1111/EssentialCraft4Unofficial) to Minecraft 1.20.1 and 1.21.1. The original was made by TheLMiffy1111 and contributors, based on Modbder's EssentialCraft 3. It is a magic mod built around one form of energy, MRU (Magical Radiation Units): machines gather it, Bound Gems carry it through the air, crystals and batteries store it, and it powers machines, tools, armor and rituals. Machines leak MRU as they work, and the clusters the leaks form slowly corrupt anyone who stays too close.

Everything from the original is ported, except what was removed on purpose (listed in the in-game appendix). New chapters, monsters and bosses carry the game past where the original stopped, and the research book has been rewritten as a step-by-step guide: a main line of 23 chapters, from your first elemental drops to the final boss, plus side chapters you can build whenever you like.

### Screenshots

![The Research Book: the main line, side chapters and your next step](https://cdn.modrinth.com/data/cached_images/96411df1f3e40852e7f36cb72517d01a8038030b.png)
*The Research Book: the main line, side chapters and your next step*

![An early base: Magician Table, Radiating Chamber and generators linked by Bound Gems](https://cdn.modrinth.com/data/cached_images/385c97e5b7c38466d54a46c7c54cbc72992d28c8.jpg)
*An early base: Magician Table, Radiating Chamber and generators linked by Bound Gems*

![Hoanna at night: a destroyed town under two moons and the MRU aurora](https://cdn.modrinth.com/data/cached_images/9f39cdb206736a3f4e91ce0d03d5e3d21f622eed_0.webp)
*Hoanna at night: a destroyed town under two moons and the MRU aurora*

![The Heart of Calamity and its four pillars](https://cdn.modrinth.com/data/cached_images/25c3ad67124eb3190d78410c3b8d16079538c368.png)
*The Heart of Calamity and its four pillars*

![The Verdict Blade's Judgment strikes the hostile creatures all around](https://cdn.modrinth.com/data/cached_images/1a7e92c79499b27d9168aab3609ae4ff4dc02707.jpg)
*The Verdict Blade's Judgment strikes the hostile creatures all around*

![Element Burst, an awakening of the Ember Elemental Sword](https://cdn.modrinth.com/data/cached_images/f421431cb1a8cd1e8961d2f51b1117ff8b8c0b6e.jpg)
*Element Burst, an awakening of the Ember Elemental Sword*

### Installation

Install the same file on the client and server. Choose one row for your game version and loader.

| Minecraft | Loader | Java | Required mods |
|---|---|---|---|
| 1.20.1 | Forge 47.4.13+ | 17 | Curios API 5.14+ |
| 1.20.1 | Fabric Loader 0.16.10+ | 17 | Fabric API 0.92.6+ and [Trinkets 3.7.2+](https://modrinth.com/mod/trinkets/version/3.7.2) |
| 1.21.1 | NeoForge 21.1.265+ | 21 | Curios API 9.6.1+ |
| 1.21.1 | Fabric Loader 0.16.10+ | 21 | Fabric API 0.116.18+ and Trinkets 3.10.0+ |

JEI displays machine recipes. For EMI, install JEI alongside it. On 1.20.1, the MRU Converter can also supply mana to Botania. If you use Sodium 0.5 on 1.20.1 Fabric, install Indium for mimic block rendering.

Back up your world before switching loaders. When you first join a Fabric world with Curios data, compatible accessories move to Trinkets slots. Other items go to your inventory or drop at your feet if it is full. Items from mods that are not installed stay in the old data and move on a later login once those mods are installed. Keep a backup for switching back. On 1.20.1 Fabric, copy the server configuration from the world's `serverconfig/` folder to `config/` before starting the server.

Worlds from 1.1.0 and 1.2.0 can be upgraded to the current version directly. Back up the world before upgrading.

On first join you receive the Research Book. Hold **Ctrl** over an item's tooltip to open its page.

### Differences from EssentialCraft 4 Unofficial

The full list, including where every renamed item went, is in the Research Book under **Appendix · Changes from EC4**.

**New**

- Nine matrix ranks, broken through by winning trials at the Matrix Crucible.
- The Ley Projector, which turns MRU into ore inside the machine, and its upgrade, the Ley Condenser.
- The Inquisitorium chapter, modules and the Computer Terminal for the Computer Guy's Suit, Demonic Renown for demon trades, attunement for armor and weapons, and two final chapters ending with the Heart of Calamity.
- Hoanna expanded with new structures, the mana tide and ley storms; 13 new monsters and 6 new bosses in all.
- The MRU Converter outputs energy through the loader’s energy API. Fabric uses Team Reborn Energy.

**Changed and removed**

- Baubles are worn in Curios or Trinkets slots (two rings, a necklace and a belt), and only one of each kind takes effect.
- Machines never dig or place blocks in the world: the Magical Quarry, activators, block breakers and the Magical Replanter are gone. Explosions from the mod never break blocks.
- Removed the machines that made mob farms trivial (Spawner Collector, Darkness Obelisk, Monster Duplicator, Monster Holding Device), the large-scale world tools (Biome Wand, Weather Controller, MRU Chunk Loader) and the Magical Inventory Manager network, which could duplicate or eat items.
- Void armor and the Computer Guy's Suit are no longer invulnerable while charged; they have real armor points and extra health instead.
- Corruption blocks and the Corruption Cleaner are not ported, since the original never switched corruption spreading on.
- Many bugs of the original are fixed, including a few that players relied on, such as the Moon Well running at full rate above its height limit.
- The original's integrations (CraftTweaker, Blood Magic, Thaumcraft, Tinkers' Construct, Waila) are gone, and so are the third-party music discs and sounds (see [CREDITS.md](CREDITS.md)).

### Building from source

Check out the branch named for your Minecraft version. Use JDK 17 for `1.20.1` and JDK 21 for `1.21.1`. On Windows use `gradlew.bat`.

| Branch | Loader | Build command | Output |
|---|---|---|---|
| `1.20.1` | Forge | `./gradlew :forge:build` | `build/libs/` |
| `1.20.1` or `1.21.1` | Fabric | `./gradlew :fabric:build` | `fabric/build/libs/` |
| `1.21.1` | NeoForge | `./gradlew :neoforge:build` | `build/libs/` |

The Forge build is named `EssentialCraft5Unofficial-<version>.jar`. Release downloads use the name `EssentialCraft5Unofficial-forge-1.20.1-<version>.jar` for the same file.

The `common` module holds shared code and resources. Fabric builds generate a separate source tree in `fabric/build/`. Edit the sources or the rules in `fabric/port/` to make changes. The build checks replacements against the original source.

To build only Forge or NeoForge, add `-PnoFabric` to skip Fabric setup and dependency resolution. For data generation, run `:forge:runData` or `:neoforge:runData`, then `python tools/guide/make_traditional.py --lang-only`. Run game tests with `:forge:runGameTestServer`, `:neoforge:runGameTestServer` or `:fabric:runGametest`.

### License and credits

- Licensed under [CC BY-SA 4.0](LICENSE), the same license as the original works. You may share and adapt this mod, including in modpacks, as long as you give credit and share your adaptations under the same license.
- This work is a derivative of **EssentialCraft 4 Unofficial** and **DummyCore Unofficial** by **TheLMiffy1111**, with **mrAppleXZ**, **InfinityStudio** and other contributors, which are in turn derivatives of **EssentialCraft 3** and **DummyCore** by **Modbder**. All are licensed under CC BY-SA 4.0.
- **Roinflam** ported the code to Minecraft 1.20.1 and 1.21.1. Most textures, models, sounds and translations come from EssentialCraft 4 Unofficial. Full attribution and the list of changed assets are in [CREDITS.md](CREDITS.md).
- A few GUI backgrounds and recolored textures inherited from the original are based on Minecraft's own textures. Those parts belong to Mojang Studios and are not covered by CC BY-SA.
- This project is not affiliated with or endorsed by Modbder or TheLMiffy1111.

</details>

<details>
<summary><h2>中文</h2></summary>

**源质魔法5非官方版**是[源质魔法4非官方版](https://github.com/TheLMiffy1111/EssentialCraft4Unofficial)（TheLMiffy1111 等人）的 Minecraft 1.20.1 和 1.21.1 移植，源质魔法4非官方版本身源自 Modbder 的源质魔法3。这是一个围绕单一能量 MRU（魔法辐射单位）展开的魔法模组：机器收集 MRU，绑定宝石隔空输送 MRU，晶体和电池储存 MRU，再由 MRU 驱动机器、工具、盔甲与仪式。机器运转时会泄漏 MRU，泄漏形成的聚集体会逐渐腐化长时间待在附近的玩家。

原作的内容已全部移植，有意去掉的除外（清单见游戏内附录）。在此之上，新增的章节、怪物与首领把游戏延续到原作止步之处以后；研究手册也重新编写为循序渐进的教程：主线共 23 章，从第一批元素掉落物一直到最终首领，另有可随时制作的支线章节。

### 截图

![研究手册：主线、支线与下一步](https://cdn.modrinth.com/data/cached_images/96411df1f3e40852e7f36cb72517d01a8038030b.png)
*研究手册：主线、支线与下一步*

![前期基地：魔力工作台、辐射仓与用绑定宝石连接的产能器](https://cdn.modrinth.com/data/cached_images/385c97e5b7c38466d54a46c7c54cbc72992d28c8.jpg)
*前期基地：魔力工作台、辐射仓与用绑定宝石连接的产能器*

![海纳尔的夜晚：双月与 MRU 光幕下的城镇废墟](https://cdn.modrinth.com/data/cached_images/9f39cdb206736a3f4e91ce0d03d5e3d21f622eed_0.webp)
*海纳尔的夜晚：双月与 MRU 光幕下的城镇废墟*

![天灾之心与四根灾柱](https://cdn.modrinth.com/data/cached_images/25c3ad67124eb3190d78410c3b8d16079538c368.png)
*天灾之心与四根灾柱*

![裁决之刃的「断罪」：电弧同时打击周围的敌对生物](https://cdn.modrinth.com/data/cached_images/1a7e92c79499b27d9168aab3609ae4ff4dc02707.jpg)
*裁决之刃的「断罪」：电弧同时打击周围的敌对生物*

![余烬元素剑的觉醒「元素爆发」](https://cdn.modrinth.com/data/cached_images/f421431cb1a8cd1e8961d2f51b1117ff8b8c0b6e.jpg)
*余烬元素剑的觉醒「元素爆发」*

### 安装

客户端和服务端安装同一份文件。按游戏版本和加载器选择下表中的一行。

| Minecraft | 加载器 | Java | 必装模组 |
|---|---|---|---|
| 1.20.1 | Forge 47.4.13 及以上 | 17 | Curios API 5.14 及以上 |
| 1.20.1 | Fabric Loader 0.16.10 及以上 | 17 | Fabric API 0.92.6 及以上、[Trinkets 3.7.2 及以上](https://modrinth.com/mod/trinkets/version/3.7.2) |
| 1.21.1 | NeoForge 21.1.265 及以上 | 21 | Curios API 9.6.1 及以上 |
| 1.21.1 | Fabric Loader 0.16.10 及以上 | 21 | Fabric API 0.116.18 及以上、Trinkets 3.10.0 及以上 |

安装 JEI 可以查看机器配方。使用 EMI 时也需要同时安装 JEI。1.20.1 安装植物魔法后，MRU 转换器还可以输出魔力。1.20.1 Fabric 使用 Sodium 0.5 时，请同时安装 Indium，以便正常显示拟态方块。

更换加载器前请备份存档。带着 Curios 饰品首次进入 Fabric 版时，符合条件的饰品会移入 Trinkets 的对应槽位。放不下的物品会移入背包，背包满时会掉在脚边。未安装的模组的物品会保留在旧数据中，装回对应模组后再次登录即可继续迁移。切回原加载器时请使用备份。1.20.1 Fabric 版沿用服务端配置时，请在开服前把世界目录 `serverconfig/` 中的本模组配置复制到 `config/`。

1.1.0 和 1.2.0 的存档可以直接升级到当前版本，升级前请备份存档。

玩家第一次进入世界时会获得研究手册。在物品提示上按住 **Ctrl** 即可翻到介绍该物品的页面。

### 与源质魔法4非官方版的区别

完整清单（包括每件改名物品的去向）见研究手册的「附录 · 与原作的不同」。

**新增**

- 九个矩阵阶，在矩阵淬炼台赢得试炼后逐阶突破。
- 地脉投影仪：消耗 MRU 在机器内部投影出矿物，不挖掘世界里的方块；后期可升级为地脉凝聚器。
- 审判庭一章、宅男套装的模块与宅男终端、恶魔交易的契约之誉、盔甲与武器的同调，以及以天灾之心收尾的最后两章。
- 海纳尔新增多种结构以及魔力潮汐与地脉风暴；全模组共新增 13 种怪物和 6 个首领。
- MRU 转换器通过加载器对应的能量接口输出能量。Fabric 版使用 Team Reborn Energy。

**调整与移除**

- 原作的 Baubles 饰品改为佩戴在 Curios 或 Trinkets 饰品栏中（两枚指环、一条项链、一条腰带），同一种饰品只有一件生效。
- 机器不再挖掘或放置世界里的方块：魔力采石场、执行器、方块破坏器和补种器已移除。本模组的爆炸一律不破坏方块。
- 移除了让刷怪塔过于简单的机器（刷怪笼采集者、黑暗方尖碑、怪物复制器、怪物约束装置）、大范围改动世界的工具（生态魔杖、天气控制器、MRU 区块加载器），以及可能复制或吞掉物品的魔力仓库管理器。
- 虚空套装与宅男套装不再「有电即无敌」，改为提供真正的护甲值和额外生命值。
- 腐化方块与腐化清除器未移植，因为原作从未开启腐化扩散。
- 修复了原作的大量问题，其中包括部分玩家当作窍门使用的问题，例如月亮井在高度上限以上仍满产。
- 移除了原作与其他模组的联动（CraftTweaker、血魔法、神秘时代、匠魂、Waila），版权属于第三方的唱片音乐与音效也未收录（见 [CREDITS.md](CREDITS.md)）。

### 从源码构建

按游戏版本检出同名分支。`1.20.1` 使用 JDK 17，`1.21.1` 使用 JDK 21。Windows 下使用 `gradlew.bat`。

| 分支 | 加载器 | 构建命令 | 输出目录 |
|---|---|---|---|
| `1.20.1` | Forge | `./gradlew :forge:build` | `build/libs/` |
| `1.20.1` 或 `1.21.1` | Fabric | `./gradlew :fabric:build` | `fabric/build/libs/` |
| `1.21.1` | NeoForge | `./gradlew :neoforge:build` | `build/libs/` |

Forge 版构建产物名为 `EssentialCraft5Unofficial-<版本>.jar`，发布页的下载文件改名为 `EssentialCraft5Unofficial-forge-1.20.1-<版本>.jar`，内容相同。

共用的源码和资源在 `common` 模块中。Fabric 构建会在 `fabric/build/` 下生成独立的源码副本。修改时请编辑原始源码或 `fabric/port/` 中的规则。构建会检查替换规则与原文是否匹配。

只构建 Forge 或 NeoForge 时，可加 `-PnoFabric` 跳过 Fabric 模块的配置和依赖解析。重新生成数据时，先运行 `:forge:runData` 或 `:neoforge:runData`，再运行 `python tools/guide/make_traditional.py --lang-only`。各加载器的游戏测试任务分别是 `:forge:runGameTestServer`、`:neoforge:runGameTestServer` 和 `:fabric:runGametest`。

### 许可与致谢

- 本模组采用 [CC BY-SA 4.0](LICENSE)（知识共享 署名-相同方式共享 4.0 国际）协议，与原作相同：可以分享、改编、加入整合包，但需署名，并以相同协议发布改编作品。
- 本作品改编自 **TheLMiffy1111** 及 **mrAppleXZ**、**InfinityStudio** 等贡献者的**源质魔法4非官方版**与 **DummyCore Unofficial**，二者又改编自 **Modbder** 的**源质魔法3**与 **DummyCore**，均采用 CC BY-SA 4.0 协议。
- **Roinflam** 将代码移植至 Minecraft 1.20.1 和 1.21.1。贴图、模型、音效与译文大多取自源质魔法4非官方版，完整署名与改动素材清单见 [CREDITS.md](CREDITS.md)。
- 原作继承下来的少数界面底图和改色贴图以 Minecraft 原版贴图为底，这些部分属于 Mojang Studios，不在 CC BY-SA 授权范围内。
- 本项目与 Modbder、TheLMiffy1111 无关，也未获得其认可。

</details>
