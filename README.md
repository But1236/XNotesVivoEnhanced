<p align="center">
  <img src="docs/xnotes-enh-logo.png" width="128" alt="xnotes enh logo" />
</p>

<h2 align="center">xnotes enh</h2>

<p align="center">
  <strong>xnotes enhanced</strong> — 基于开源项目 <a href="https://github.com/shardulvs/xnotes-android">shardulvs/xnotes-android</a> 修改，专为 <strong>vivo Pad 5e + vivo Pencil 2（标准版）+ OriginOS 6</strong> 优化增强。当前版本 <strong>v0.9.15</strong>。
</p>

<p align="center">
  <a href="https://github.com/But1236/XNotesVivoEnhanced"><img src="https://img.shields.io/badge/version-0.9.15-blue?style=flat-square" alt="Version 0.9.15" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-orange?style=flat-square" alt="License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="https://github.com/But1236/XNotesVivoEnhanced/issues/new"><img src="https://img.shields.io/badge/feedback-Issues-green?style=flat-square" alt="Feedback" /></a>
</p>

<p align="center">
  <img src="docs/screenshots/editor.png" width="90%" alt="The xnotes editor with a PDF open in dark mode, annotated by hand with a note, an arrow, a highlight and an underline, and page thumbnails down the left" />
  <br />
  <em>Annotating a PDF in dark mode, with the pages inverted</em>
</p>

<p align="center">
  <img src="docs/screenshots/explorer.png" width="90%" alt="The xnotes file explorer in gallery view, showing a grid of imported book covers with page counts" />
  <br />
  <em>Browsing imported PDFs in the gallery view</em>
</p>

---

## 相比原版（shardulvs/xnotes-android）的增强与区别

### 1. 套索、选择与截图三合一
- **彻底合并「选择」与「套索」**：移除独立的 `Select` / `Screenshot` 按钮（老配置 `"select"` 自动映射到套索），工具栏更加清爽。
- **轻点即选 + 拖拽框选**：轻点元素/图片直接选中；拖拽支持 **自由选 / 矩形选** 切换；**截图套索** 合入套索配置开关。
- **粘贴/拖入图片默认自动选中**：无需额外开关，贴入或拖入后直接选中并切到套索，立即可移动/缩放。
- **选区框优化与防误触**：选区框增加最小尺寸（`68dp × 68dp`）与内边距，方便抓取小字/标点；修复选中跳位问题；支持笔长按弹出 **粘贴 / 插入图片** 菜单（带震动反馈，移动选区时绝不误触）。
- **用完切回上一工具** & **选择图片开关**。

### 2. 每笔独立颜色与双栏拾色器
- **特殊 / 默认 分段切换**：笔设置弹窗可切换每支笔使用独立 **特殊颜色** 或跟随工具栏 **默认颜色**。
- **每笔固定 3 个槽位（颜色 1/2/3）**：原地修改互不挤压，并配有黑/白快捷色、取色器、横向彩虹色相条和 **「更多颜色」双栏拾色器**（左侧光谱 + 右侧色板与 6 个最近颜色）。
- **工具栏最近 3 色联动**：当前笔为特殊模式时工具栏显示最近 3 个特殊颜色，为默认模式时显示最近 3 个默认颜色；点击仅直接改当前笔颜色，不覆盖笔内固定槽位。
- **笔图标实时着色**：每支笔的图标按自身颜色渲染，并弱化全站强调色、加深选中态灰底，视觉更克制清爽。

### 3. 取色器触控笔悬停预览
- 触控笔**不落屏**即可实时取色：笔尖下方显示白边黑芯**十字准星**，正上方显示**圆形取色预览**（靠近屏幕顶部时自动翻到下方）。

### 4. 插入空白增强
- **移除彩色 `Room` 条与关闭按钮**，界面更干净。
- **支持向上插入空白**：拖动时上半部分随笔尖上移、页面上端与边框同步向上生长、上一页同步上移，底边保持不动；跨越起点可实时切换上/下方向。
- **保持页面长度模式**：新增 **「割开 | 覆盖」** 分段选择——割开模式保持页高不变并支持精确切割、自动溢出到相邻页（含邻页实时预览及自动新建页，支持一步撤销）；覆盖模式直接删除区域内元素并截断跨边对象。

### 5. 通用 WebDAV 多云盘同步
- **零额外依赖支持多 WebDAV 云盘并行同步**（内置坚果云 / InfiniCLOUD / Koofr 预设），每个云盘可独立设置自动同步、下载新笔记、检查间隔及同步笔记列表。
- **全新「云同步」卡片轮播界面**：首尾带阻尼回弹轮廓，未同步区采用首页缩略图预览，已同步区采用纯文本列表与取消同步云图标；侧边栏改为手绘云图标。
- **总设置精简**：Google Drive 与 WebDAV 分组独立，总设置仅保留「仅 Wi-Fi」。

### 6. 全新扁平四色渐变图标 & 极简关于页
- 替换为纯白底扁平柔角四色渐变 `X` 新图标（交叉处保留锐利缺口）。
- 重做极简关于 / 反馈页（`xnotes - enh`、版本号、GitHub 链接与包含原仓库及 MIT 协议的开源软件声明弹窗）。

### 7. vivo 超级拖拽 & vivo Pencil 2 深度适配
- **vivo 超级拖拽 / 原子岛图片拖入**：支持从系统拖拽图片直接插入笔记或无限画布。
- **vivo PenEngine SDK `1.0.0.12`**：支持 **双击手势自定义**（带原生震动反馈）、**书写振动反馈开关**、**实时低延迟笔迹预测开关**、**返回主页 `<` 按钮外圈电量环**。
- *说明*：受限于 OriginOS 6 系统白名单机制，笔身上下滑不向第三方 App 回调，因此不包含笔身上下滑。

### 8. 反馈与仓库指向
- 应用内“关于”页面的仓库地址、反馈/提建议（Issue）与许可证链接均已指向本仓库：[But1236/XNotesVivoEnhanced](https://github.com/But1236/XNotesVivoEnhanced)。

---

## 原版说明（Upstream Features）

- **Ink that feels like a pen**: pressure-sensitive and low latency, with pens and highlighters.
- **Neon glow**: make any pen glow.
- **Disappearing ink**: ink that fades away on its own, great for teaching and presenting.
- **Tape**: cover answers with tape and tap to peel it back, for testing yourself.
- **Shape snapping**: draw a rough shape, hold, and it snaps clean.
- **Sharp at any zoom**: ink and PDFs stay crisp however far you zoom in.
- **Notebooks and an infinite canvas**: pages when you want structure, endless space when you don't.
- **Book layouts**: single, double or cover pages, scrolling or page flips.
- **PDF import**: bring in any PDF and write all over it.
- **Room for side notes**: widen a PDF's margins on any edge and take notes on the side.
- **Insert space**: drag anywhere on a page to open up room there, even in the middle of a PDF.
- **PDF text markups**: highlight, underline and strike out text, add comments, search it.
- **PDF colour filters**: invert, sepia, contrast, brightness, multiply and screen.
- **Images stay untouched**: filter a PDF and its photos and images keep their true colours.
- **Dark and OLED modes**: easy on the eyes at night, true black on OLED screens.
- **Real PDF export**: sharp vector output with selectable text, links and bookmarks.
- **Markdown**: write in markdown and it formats as you type.
- **Typed notes**: tables, LaTeX equations and code highlighting, right on the page.
- **Audio recording**: record a lecture as you write, and your ink replays in sync with it.
- **20+ page templates**: Cornell, planners, music staves, isometric and more.
- **Endless themes**: any accent colour, eight styles for each, dual tone and Material You.
- **Make it yours**: rearrange the toolbar, float it or dock it on any edge, and pick its size.
- **Split view**: two notes side by side.
- **A real file explorer**: grid, gallery, list, column and timeline views, with plenty to customise.
- **Your notes, your folders**: notes are saved as files in a folder you choose, not locked away in an app's database, so you stay in full control of them.
- **Works with stylus pens**: S Pen and many others.
- **Always editable**: nothing gets flattened, so every stroke can be moved, restyled or erased later.
- **Private**: open source, no account, no ads, no tracking. Your notes leave the device only if you turn on Google Drive sync.

## Stylus pens

These are the pens that users reported problems with, and support for them has been added. This is not an exhaustive list: xnotes works with many other pens as well.

How a pen's button behaves depends on what the pen reports to Android:

- **Hold:** hold the button to switch to a tool (eraser, pan) while you write, or while hovering if "Activate during hover" is on.
- **Click:** a click runs an action (toggle eraser, undo).

| Pen | Button | What you can set |
|---|---|---|
| Samsung S Pen | Hold | A tool while held |
| OnePlus Stylo | Hold and click | A tool while held, an action on a click |
| Xiaomi Focus Pen Pro | Pinch, as hold and click | A tool while pinched, an action on a quick pinch. Double-tap and slides need Xiaomi's own software ([#378](https://github.com/shardulvs/xnotes-android/issues/378)). |
| Redmi Smart Pen | Two buttons, click | An action for each button |
| Positivo Vision Pen | Two buttons, hold | A tool for each button |
| Honor Magic-Pencil 4s | Click | An action on a click |
| Huawei M-Pencil 3 | Double-tap on the barrel | An action on a double-tap |
| Lenovo Tab Pen Plus | Click | An action on a click |

You set all of these in Preferences, under Input.

**If your pen is not listed above** and its button doesn't work, install [stylus diagnostics](https://github.com/shardulvs/stylus-diagnostics/releases), record yourself pressing the button, and attach the report to a [new issue](https://github.com/shardulvs/xnotes-android/issues/new). If Android passes the button to apps at all, support can usually be added.

## Install

| Channel | |
|---|---|
| [GitHub Releases](https://github.com/But1236/XNotesVivoEnhanced/releases/latest) | Signed APK |

## Build from source

Needs JDK 17, NDK 27.0.12077973 and CMake 3.22.1.

```bash
git clone https://github.com/But1236/XNotesVivoEnhanced.git
cd XNotesVivoEnhanced
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug
```
