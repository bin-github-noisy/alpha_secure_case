# 余烬携行 / Ember Haul

一个《Minecraft》Fabric 模组，模组 ID 为 `alpha_secure_case`。核战后的废土题材携行装备：带安全箱槽位的箱子、多种背包、会磨损插板的防弹胸挂、可插拔的防弹插板，以及用血红色粉笔画的仪式圈。

- 游戏版本：Minecraft 26.3
- 加载器：Fabric Loader 0.19.5
- 依赖：Fabric API 0.162.0+26.3
- 需要 Java 25

## 内容

**安全箱（6 种）**：Alpha、Epsilon、Gamma、Theta、Lambda、Kappa。安全箱放在背包界面盾牌槽旁边的安全箱槽位里，箱内物品不受死亡掉落和 `keepInventory` 规则影响；箱子有储物空间和重量，重量会降低移动速度。

**背包（8 种）**：旅行包、核战前军用小挎包、LolKek 3F Transfer 旅行背包、COMM 3 BVS 稳固系统背包、LBT-1476A 3 日行军背包、萨尼塔医生的医疗包、老游击队员（Partizan）挎包、USSOCOM SATL Bridger 突击背包。背上后会显示在角色背后，装进背包槽后按 N 键打开。其中 COMM 3 BVS 带雷达，显示 3 个区块内的玩家与敌对生物。背包最多套 3 层。

**防弹胸挂（7 种）**：TV-115B、FCPC V6、MBSS、Stich Profi Stich Defense mod.2、6B45、SS LV-119（黑色与「国家应急」两款）。穿在胸甲槽里代替胸甲，按 V 键打开界面放东西和装插板。胸挂本身没有耐久，受击时只磨损两块防弹插板的耐久，插板耐久耗尽就碎裂移除；护甲、韧性和抗性提升由插板等级与胸挂等级叠加换算。

**胸挂物品轮盘**：所有胸挂（包括附加包注册的胸挂）都支持，无需额外配置。

- 默认按住 **C**，鼠标指向物品后松开，或左击确认。鼠标移回圆心松开、右击或按 Esc 取消。按键可在控制设置中修改。
- 按储物格顺序显示物品，不显示插板槽。每页最多 16 格，滚轮翻页。
- **切换 TaCZ 枪械**：选中枪械会直接换到主手，原主手物品换入该枪所在的格子。空手时直接取枪，不会触发枪械的右键操作。无需安装 TaCZ 也能使用其他轮盘功能。
- **收纳主手物品**：主手有物品且胸挂有空位时，轮盘末尾显示一个「＋」空格。选中它可将一件物品放入第一个空储物格，剩余数量留在主手。胸挂全空时也能按住 C，向上选「＋」收纳。
- 食物、可饮用药水、弓、盾等需要长按的物品会换到主手，不会自动使用。主手为空时直接取出；有物品时把它换回胸挂原格。换好后自行按住右键使用。
- 胸挂每格限一件，原主手多出的数量会并入同类堆叠或放进物品栏空格。若空间不足或胸挂不允许放入原主手物品，会提示并取消交换，物品保持原位。
- 雪球等即时物品仍会直接使用，使用后恢复原主手。轮盘不会替你放置方块、与实体交互或换掉身上的胸挂。

**防弹插板（8 种）**：钢、陶瓷、钛合金、复合陶瓷、碳化硼陶瓷、碳化硅复合、陶瓷钛合金、石墨烯复合。

**敌对拾荒者**：主世界的夜晚和洞穴等黑暗处会像原版敌对生物一样自然刷新（刷怪蛋在创造页签「杂项」段里），见人就打。生成时随机配装：主手拿一把随机 TaCZ 枪械（没装 TaCZ 时换成铁剑），胸甲槽穿一件随机防弹胸挂，插板槽要么空着、要么只装钢制 / 陶瓷这类 1~2 级低等级插板；插板同样会给它加护甲与韧性，受击时照常磨损，打碎后护甲跟着掉。击杀后身上的防弹胸挂 100% 掉落（连同里面装着的插板），主手武器有一半概率掉落。手持已激活 DSP 无线电收发器的玩家不在它的目标里：激活时间内拾荒者把这名玩家当中立对象，既不主动攻击，也不因为他先动手而还击。

**其他**：Digital Secure DSP 无线电收发器（手持右键红石块激活 10 分钟，激活期间手持它拾荒者会把你当作中立对象；物品栏里有剩余时长进度条，换手或放进背包后计时照走）、Medbrat 针剂包（右键打开 3×3 储物格，只收带药水效果的物品）、血红色粉笔（右键地面画出 5×5 仪式圈，圈内右键献上 1~5 件供品，空手右键点燃，按供品价值换回 1~5 件战利品）、野外生成开关、数据驱动附加包教程书。

**野外生成热开关**：拾荒者和 UN 士兵的自然生成可以随时在游戏里单独开 / 关，不用改配置也不用重启。拿创造页签「杂项」段里的「野外生成开关」物品右键切换拾荒者，潜行 + 右键切换 UN 士兵；或者用命令 `/alphasecure spawn <scavenger|un_soldier|all> <on|off|toggle>`（`/asc` 是同义短名，`/alphasecure spawn status` 查看当前状态，需要 OP）。开关状态跟着存档保存，新存档默认两个都开着；关掉只拦自然刷怪，刷怪蛋、刷怪笼和 `/summon` 照旧能生成。

## 数据驱动附加包

安全箱、背包、防弹胸挂和防弹插板都不是在代码里写死的，游戏启动时从数据文件注册：

| 类型 | 数据目录 |
| --- | --- |
| 安全箱 | `data/alpha_secure_case/secure_case/*.json` |
| 背包 | `data/alpha_secure_case/backpack/*.json` |
| 防弹胸挂 | `data/alpha_secure_case/chest_rig/*.json` |
| 防弹插板 | `data/alpha_secure_case/plate/*.json` |

文件名去掉 `.json` 就是物品名。因为要在启动时注册物品，附加包**必须是一个 Fabric 模组 jar**（普通数据包不行）。

### 做法

1. 新建一个 Fabric 模组工程，在 `fabric.mod.json` 的 `depends` 里写上 `"alpha_secure_case": "*"`；
2. 把数据 JSON 放进 `src/main/resources/data/alpha_secure_case/<类型>/<物品名>.json`；
3. 补上物品定义、模型、贴图、语言文件和配方（见下面的「配套资源」）；
4. 构建 jar 放进 `.minecraft/mods/`，启动游戏。

一个附加包的最小骨架：

```
mypack/
├── fabric.mod.json
├── data/
│   ├── alpha_secure_case/backpack/big_pack.json
│   └── mypack/recipe/big_pack.json
└── assets/mypack/
    ├── items/big_pack.json
    ├── models/item/big_pack.json
    ├── textures/item/big_pack.png
    └── lang/zh_cn.json
```

`fabric.mod.json` 至少要有这些字段（不需要入口点，纯数据 + 资源就能跑）：

```json
{
  "schemaVersion": 1,
  "id": "mypack",
  "version": "1.0.0",
  "environment": "*",
  "depends": {
    "minecraft": "~26.3",
    "alpha_secure_case": "*"
  }
}
```

### 数据字段

**通用字段**（背包、胸挂、插板都支持）：

- `id` — `命名空间:物品ID`，不写就用 `alpha_secure_case:<文件名>`。想用自己的命名空间就写它；
- `rarity` — `common` / `uncommon` / `rare` / `epic`，缺省 `uncommon`；
- `tooltip_prefix` — 提示文本前缀，缺省跟文件名一样；
- `order` — 创造模式页签里的排序，越小越靠前，缺省 `0`。

**安全箱**（`secure_case/*.json`）：

- `width` / `height` — 主储物格列数与行数，缺省 `2×2`；
- `extra_width` / `extra_height` — 右侧加宽的侧袋格数，缺省 `0`；
- `weight` — 负重 kg，缺省按格数算（至少 1），负重会降低移动速度；
- `grant_on_first_join` — `true` 表示首次进入存档时赠送；首次进存档只会发一只带标记的安全箱（模组自带的是 Alpha），附加包一般不用写，免得抢掉默认赠送的那只；
- `remark` — 提示里的说明文字，可写一个字符串或多行字符串数组，也可以写 `remark_key` 指向语言键；
- 安全箱的 ID 固定为 `alpha_secure_case:<文件名>`，不支持 `id` 字段；
- 全局上限是宽 4 列、高 5 行（含侧袋），超出的文件会报错并跳过。

```json
{
  "width": 3,
  "height": 3,
  "extra_width": 1,
  "extra_height": 2,
  "weight": 5.5,
  "remark": ["从军需库里拖出来的货色。"]
}
```

**背包**（`backpack/*.json`）：

- `compartments` — 分区数组，每项 `[列, 行]` 或 `{"columns": 列, "rows": 行}`，例如 `[[4,3],[2,1]]`；
- 也可以写 `columns` / `rows` 加可选的 `extra_pouches`（额外 1×1 副袋个数）代替 `compartments`；
- 每个分区每边 1~9 格，超出会报错跳过；
- `grant_on_first_join` — `true` 表示首次进入存档自动发一只；首次进存档只会发排序最靠前的那一只带标记的背包（模组自带的是小挎包），附加包一般不用写，免得抢掉默认赠送的那只；
- `radar` — `true` 表示背在身上显示 3 个区块内的玩家与敌对生物；
- `mount` — 模型挂载参数，见下面「mount 字段」；
- 背包套包最多 3 层，这个上限是全局写死的，数据里改不了。

```json
{
  "id": "mypack:big_pack",
  "compartments": [[4, 3], [2, 1]],
  "rarity": "epic",
  "tooltip_prefix": "big_pack",
  "order": 20,
  "mount": {"scale": 0.72, "center_y": 0.375, "anchor_z": 0.21}
}
```

**防弹胸挂**（`chest_rig/*.json`）：

- `compartments`、`rarity`、`tooltip_prefix`、`id`、`order` 都和背包一样；
- `tier` — 胸挂等级，正整数，缺省 `1`；
- 每件胸挂固定带 2 个防弹插板槽（只收防弹插板），排在储物格前面；
- 胸挂本身没有耐久，受击时只磨损两块插板的耐久，插板耗尽就碎裂移除；
- 抗性提升与保护按 `tier` 和两块插板的 `level` 换算：`等级 = 向下取整((tier × rig_weight + 插板 level 之和 × plate_weight) ÷ divisor)`，权重、除数、上下限写在 `data/alpha_secure_case/chest_rig_effect.json`，插板槽为空时不生效；
- 插板写了 `"resistance": false` 就只参与保护和护甲，不参与抗性提升，默认 `true`；
- `mount` — 模型挂载参数，见下。

**防弹插板**（`plate/*.json`）：

- `level` — 插板等级，正整数，缺省 `1`；
- `resistance` — 是否参与抗性提升，缺省 `true`；
- `armor` / `toughness` — 护甲与韧性，缺省 `3.0` / `1.0`，不能为负；
- `durability` — 耐久，缺省 `300`，至少 1，受击时消耗；
- `rarity`、`tooltip_prefix`、`order`、`id` 同上。

```json
{
  "id": "mypack:heavy_plate",
  "level": 3,
  "resistance": true,
  "armor": 6.0,
  "toughness": 2.5,
  "durability": 900,
  "rarity": "epic",
  "tooltip_prefix": "heavy_plate",
  "order": 9
}
```

### mount 字段

背包和胸挂共用，决定模型怎么贴在玩家躯干上：

- `scale` — 模型缩放，胸挂缺省 `0.75`，背包缺省 `0.72`；
- `center_x` / `center_y` — 模型中心相对躯干的位置，单位方块，`center_y` 缺省 `0.375`；
- `anchor_z` — 贴背锚点的归一化偏移，胸挂按「模型中心 z = 后背表面 − anchor_z × scale」算；
- `center_z` — 直接指定模型中心 z 偏移，写了它就不看 `anchor_z`，适合前后袋居中的模型；
- 都不写时按模型包围盒最靠后的点贴背。

数值拿不准就照着现成的数据文件改。

### 配套资源

- 物品定义：`assets/<命名空间>/items/<物品名>.json`
- 物品模型：`assets/<命名空间>/models/item/<物品名>.json`（普通原版模型即可）
- 贴图：`assets/<命名空间>/textures/item/<物品名>.png`
- 物品名：`item.<物品 ID 的命名空间>.<物品名>`（默认命名空间下是 `item.alpha_secure_case.<物品名>`）
- 背包提示：`tooltip.alpha_secure_case.<前缀>_capacity`、`_usage`、`_normal`、`_remark`、`_remark2`
- 胸挂提示：在上面五个之外再加 `_armor`、`_plate_filled`、`_plate_empty`
- 插板提示：`tooltip.alpha_secure_case.<前缀>_remark`（等级、属性、耐久另有模组自带的统一文案）
- 配方：`data/<命名空间>/recipe/<物品名>.json`，可以不写

示例物品定义 `assets/mypack/items/big_pack.json`：

```json
{
  "model": {
    "type": "minecraft:model",
    "model": "mypack:item/big_pack"
  }
}
```

### 常见坑

1. 物品 ID 不能和已有物品重复，重复或写坏的数据文件会被跳过，并在日志里报错；也别和本模组的数据文件同名（同名以先扫描到的为准）。
2. 数据文件只在启动时读一次，改完要重开游戏。
3. 每个储物分区每边 1~9 格；安全箱宽不超过 4、高不超过 5。
4. 本模组自带的 6 个安全箱、8 个背包、7 个胸挂和 8 个插板数据文件都可以复制当模板。
5. 附加包的 `fabric.mod.json` 里 `depends` 一定要写 `alpha_secure_case`。
6. 注册出来的物品会自动出现在创造模式物品栏的「余烬携行」页签里：安全箱在「安全箱」段（按格数从小到大排），背包在「背包」横幅下，胸挂和插板在「防弹胸挂」横幅下（按 `order` 排），不用自己加页签。
7. 日志里能查到注册结果（`Registered N backpack(s): 名字(尺寸)`、`Registered N chest rig(s)`、`Registered N ballistic plate(s)`、`Registered N secure case(s), grid 宽x高`）；解析失败会有 `Failed to parse ...` 报错。

游戏里还有一本《数据驱动附加包教程》书（用书加两张纸合成，或者在「余烬携行」页签的「杂项」段拿），写了背包、胸挂和插板的字段、挂载参数和配套资源要求，和本节的对应部分一致。

## 安装

1. 安装 Fabric Loader（0.19.5 或更高）与 Fabric API（0.162.0+26.3 或更高）。
2. 把构建出的 jar 放进 `.minecraft/mods/`。
3. 启动游戏，在创造模式物品栏的「余烬携行」页签里找到全部物品。

## 构建

需要 JDK 25 与支持 `net.fabricmc.fabric-loom` 1.17 的 Gradle（也可以用 IntelliJ IDEA 直接导入本目录，交给 IDEA 里的 Gradle 处理）：

```
gradle build
```

产物在 `build/libs/`。

## 仓库结构

- `src/` — Java 源码、资源（模型、贴图、语言文件、数据文件）
- `tools/` — 模型烘焙、网格减面、预览渲染等 Python 脚本
- `previews/` — 物品模型的预览渲染图
- `build.gradle` / `gradle.properties` / `settings.gradle` — 构建配置

## 仓库

源码同步在 <https://github.com/bin-github-noisy/alpha_secure_case>（`main` 分支）。
每次改动后用 `python3 tools/push_to_github.py` 同步。

## 许可

本项目采用 [MIT 许可证](LICENSE)，版权归 `bin-github-noisy` 所有。你可以自由使用、修改、分发和再许可本模组，只需保留版权声明与许可声明。

第三方 Minecraft 与加载器组件各自保留其许可。
