# 桌面宠物 · DesktopPet（暗黑西幻地狱卡牌风）

一只蹲坐在熔岩地狱里的桌面哥布林宠物。核心闭环：**扫描回收站 → 二次确认清理 → 宠物吞噬动画 → 获得经验 → 升级进化换种族立绘**。
透明悬浮卡牌窗口常驻桌面，可拖拽漫游；清理垃圾即"投喂"，宠物会成长、进化、换立绘。

> 安全底线：只操作**回收站内**的文件；任何永久删除都必须经过**勾选式二次确认弹窗**；安全模式下只扫描不删除；绝不自动删除。

## 功能一览

- 地狱卡牌 UI：240×300 圆角熔岩卡片，顶部深色半透信息面板（暗金细边框）
  - 分层文字：大号昵称 → 种族 + 绿色 Lv 徽章 → EXP 文字 + 绿色进度条 → 图标统计行（已清理 / 释放 / 金币）
- 回收站扫描（Windows / macOS），按类型 / 大小 / 时间过滤排序，勾选投喂
- 一键清空模式（仍走二次确认弹窗，安全模式下禁用）
- 吞噬动画、升级特效、五阶段种族进化立绘切换
- 进化路线图窗口、设置面板（昵称 / 升级曲线 / 安全开关 / 背景预设 / 种族预览）
- 全量 JSONC 配置（带 `//` 注释，可直接文本编辑）、完整运行日志
- 定时扫描提醒（只提醒不删除）、宠物拖拽漫游、气泡面板显隐

## 运行截图

**桌面卡牌**：熔岩背景圆角卡片 + 顶部信息面板（昵称 / 种族 + Lv 徽章 / 绿色经验条 / 图标统计行），中部哥布林立绘无遮挡。

![桌面宠物卡牌](docs/screenshots/pet-card.png)

**回收站扫描**：地狱主题扫描窗，筛选 / 勾选表格 / 状态栏；投喂前必须二次确认。

![回收站扫描窗口](docs/screenshots/scan-window.png)

**设置面板**：昵称、经验曲线、安全开关、背景预设下拉、种族路线预览，全部对应 config.json。

![设置窗口](docs/screenshots/settings-window.png)

**进化路线图**：五阶段种族立绘进化链与当前进度。

![进化路线图](docs/screenshots/roadmap.png)

## 环境要求

| 项目 | 要求 | 说明 |
| --- | --- | --- |
| JDK | **21**（必须，`maven-compiler-plugin` release=21） | 推荐 OpenJDK 21；JDK 8/11 会编译失败 |
| Maven | 无需安装 | 仓库自带 Maven Wrapper（`mvnw` / `mvnw.cmd`） |
| JavaFX | 21 | 由 Maven 依赖自动下载（含当前平台 native 库），无需手动装 SDK |
| 操作系统 | Windows 10/11 主要支持；macOS 实验性 | 回收站实现分别为 `WindowsRecycleBin` / `MacRecycleBin` |
| 其他依赖 | Gson 2.11.0 | Maven 自动拉取，用于 JSONC 配置读写 |

## 快速开始

```bash
git clone <你的仓库地址>
cd demo
```

**Windows（PowerShell / CMD）：**

```powershell
.\mvnw.cmd javafx:run
```

**macOS / Linux：**

```bash
./mvnw javafx:run
```

首次运行会自动下载 Maven 与依赖，请耐心等待。启动后桌面出现地狱卡牌宠物；右键宠物打开菜单（扫描回收站 / 一键清空 / 进化路线图 / 设置 / 退出）。

**IntelliJ IDEA 中运行：**

1. Open 项目根目录，等待 Maven 导入完成；
2. Project Structure → SDK 选择 **JDK 21**；
3. 直接运行 `org.example.demo.DesktopPetApp` 的 `main`（JavaFX 依赖已含平台 native，无需额外 VM 参数）。

> ⚠️ 若系统 `JAVA_HOME` 指向旧版 JDK（如 JDK 8），命令行构建会报 `invalid target release: 21`。
> PowerShell 会话内切换：
> ```powershell
> $env:JAVA_HOME='C:\path\to\jdk-21'
> $env:Path="$env:JAVA_HOME\bin;$env:Path"
> ```

## 打包分发（免装 JDK 运行）

```powershell
.\mvnw.cmd javafx:jlink
```

产物：

- `target/desktop-pet/`：jlink 自定义运行时镜像，双击或命令行执行 `target\desktop-pet\bin\pet.bat`（macOS/Linux 为 `bin/pet`）即可运行，目标机器**无需安装 JDK**；
- `target/desktop-pet.zip`：镜像压缩包，可直接分发。

### Windows exe（jpackage，JDK 21 自带）

在 `javafx:jlink` 生成镜像后执行（`jpackage` 位于 JDK21 的 bin 目录）：

```powershell
jpackage --type app-image --name DesktopPet --dest target\exe `
  --runtime-image target\desktop-pet `
  --module org.example.demo/org.example.demo.DesktopPetApp `
  --icon pet.ico --vendor WeCanDoing --app-version 1.0.0 `
  --java-options "-Dfile.encoding=UTF-8"
```

- 产物 `target\exe\DesktopPet\DesktopPet.exe`：双击即运行的**便携版 exe**（图标为宠物立绘）；exe 依赖同目录 `app/` 与 `runtime/`，**整目录压缩为 zip 分发**（约 52MB），解压后双击 exe 即可，目标机器免装 JDK；
- 图标需 `.ico` 格式：256×256 PNG 可按 ICO 头（22 字节）+ PNG 数据封装为 PNG 压缩 ICO；
- 若需要**单文件安装程序 exe**（双击安装到 Program Files）：改用 `--type exe`，并需预先安装 WiX Toolset 3.x（Windows  installer 打包依赖）。

## 目录结构

```
demo/
├── mvnw / mvnw.cmd / .mvn/            # Maven Wrapper（免安装 Maven）
├── pom.xml                            # JDK21 + JavaFX21 + Gson + javafx-maven-plugin(run/jlink)
├── README.md
└── src/main/
    ├── java/
    │   ├── module-info.java           # JPMS 模块声明（gson 反射需 opens config 包）
    │   └── org/example/demo/
    │       ├── DesktopPetApp.java     # 主装配：透明卡牌窗口/信息面板/菜单/投喂闭环/漫游
    │       ├── config/                # 配置层
    │       │   ├── AppConfig.java     #   全部可配置项 + 经验/升级/种族规则
    │       │   ├── ConfigService.java #   JSONC 加载(宽松模式)/带注释模板回写/原子保存
    │       │   ├── Race.java          #   种族定义（名称/解锁等级/立绘/缩放/回退色）
    │       │   └── BackgroundPreset.java # 背景预设（none/image/gradient）
    │       ├── model/                 # PetData(动态状态) / TrashItem / CleanResult
    │       ├── service/               # PetDataService(存档) / ScanTask / CleanTask(后台线程)
    │       ├── recycle/               # RecycleBinService + Windows/Mac 实现 + TrashCleaner(路径校验)
    │       ├── pet/                   # PetView(立绘/动画/进化特效) / PetState
    │       ├── ui/                    # ScanWindow / SettingsWindow / RoadmapWindow / Dialogs / Theme
    │       └── util/                  # AppLogger(滚动日志) / FileUtil(大小格式化等)
    └── resources/
        ├── config/default-config.json # 带注释默认配置样例（仓库参考）
        ├── css/hell.css               # 地狱主题样式（功能窗口/对话框/菜单）
        ├── images/pet/                # 五阶段种族立绘 stage_0X_*.png
        ├── images/ui/hell_bg.png      # 地狱熔岩背景图（卡牌与窗口共用）
        ├── images/background/         # 备用背景素材
        └── roadmap/evolution_roadmap.png # 进化路线图
```

## 运行时数据目录

程序在用户目录下维护数据（与代码分离，升级/重装不丢存档）：

```
~/.desktop-pet/
├── config.json      # 用户配置（JSONC，带 // 注释；首次启动自动生成）
├── pet.properties   # 宠物动态存档：等级/经验/清理数/释放字节/金币/窗口坐标
└── logs/pet-0.log   # 滚动运行日志（UTF-8）
```

## 配置说明（config.json）

配置文件为 **JSONC**：支持 `//` 注释，Gson 宽松模式解析；设置面板保存时按带注释模板回写，**注释不会丢失**。
仓库内样例见 [`src/main/resources/config/default-config.json`](src/main/resources/config/default-config.json)。

| 分区 | 键 | 含义 |
| --- | --- | --- |
| 顶层 | `nickname` | 宠物昵称（卡牌第一行大字，默认"胖胖"） |
| `curve` | `base` / `growth` / `baseExpPerFile` | 升级曲线：所需经验 = base × level^growth；每件文件基础经验 |
| `safety` | `safeMode` | 安全模式：只扫描不删除 |
| | `autoRemind` / `autoRemindMinutes` | 定时扫描提醒开关与间隔（分钟） |
| | `quickCleanEnabled` | 一键清空入口开关（仍二次确认） |
| `ui` | `bubbleVisible` | 卡牌顶部信息面板显隐 |
| `background` | `pet` / `window` | 宠物窗 / 功能窗口背景预设 id |
| | `presets[]` | 预设表：`kind` = none(透明) / image(classpath 图) / gradient(CSS 渐变) |
| `races[]` | `id/raceName/minLevel/portrait/scale/color` | 进化种族表：解锁等级、立绘文件名、体型缩放、回退身体色 |

生效规则：

- **设置面板保存**：立即生效（宠物背景热切换；功能窗口背景下次打开窗口生效）；
- **直接编辑 config.json**：重启程序生效；
- **JSON 写坏**：不覆盖用户文件，程序按内置默认值运行并在日志告警，修正后重启即可。

经验规则（集中于 `AppConfig`）：单件经验 = 基础经验 + 每 MB 2 点（封顶 100）+ 目录 10 点；图片/文档 ×1.2。

## 进化种族

| 等级 | 种族 | 立绘 |
| --- | --- | --- |
| Lv.1 | 残渣卵 | stage_01_residue_egg.png |
| Lv.5 | 灰牙 | stage_02_gray_fang.png |
| Lv.10 | 噬数兽 | stage_04_data_devourer.png |
| Lv.15 | 断章使 | stage_05_chapter_breaker.png |
| Lv.20 | 虚空回收站之主 | stage_06_void_recycle_lord.png |

## 安全机制

1. 删除目标仅限回收站内部路径（`TrashCleaner` 逐条校验，越界即拒绝并记日志）；
2. 永久删除前必须通过勾选式二次确认弹窗（一键清空同样走该弹窗）；
3. 安全模式 / 一键清空开关关闭时，投喂入口禁用；
4. 扫描与清理均在后台线程（`ScanTask` / `CleanTask`），不阻塞 UI；
5. 定时提醒只提示扫描，绝不触发删除；
6. 全程日志：扫描、确认、删除结果、经验、升级、配置读写均可追溯。

## 常见问题（FAQ）

- **编译报 `invalid target release: 21`**：`JAVA_HOME` 指向旧 JDK，按上文切换 JDK 21。
- **日志中文乱码**：日志为 UTF-8，PowerShell 用 `Get-Content ~/.desktop-pet/logs/pet-0.log -Encoding UTF8` 查看。
- **宠物窗口全白/经验条不显示**：透明无样式表 Scene 下 modena 控件取色不可靠，本项目信息面板与经验条均为自绘 Region，若自行改回 `ProgressBar` 可能复现该问题。
- **扫描结果为空**：确认回收站非空；Windows 实现读取 `$Recycle.Bin` 元数据，个别权限受限条目会跳过并记日志。
- **想换透明悬浮/渐变背景**：设置面板背景下拉选择，或改 config.json 的 `background.pet/window` 后重启。

## 二次开发指引

- **加种族**：config.json `races` 增加条目（minLevel 升序）+ 在 `resources/images/pet/` 放对应 `portrait` 立绘；立绘缺失时自动回退 Shape 身体（用 `color`）。
- **加背景预设**：`background.presets` 增加 `{id,label,kind,value}`；image 类型把图片放 `resources/images/ui/` 并写 classpath 路径。
- **改主题**：功能窗口样式集中在 `resources/css/hell.css`；卡牌面板样式在 `DesktopPetApp.buildBubble()`。
- **改经验/曲线规则**：`AppConfig.expToNext / expForItem / raceForLevel`。