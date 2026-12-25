# AutoClick 1.0.2 内测版

桌面名称为“AutoClick 内测”，包名为 `com.lumostech.autoclick.beta`，当前内测包版本为 `1.0.2-beta`，版本号为 4。最低系统为 Android 7.0。正式版沿用包名 `com.lumostech.autoclick`；仓库里保留的未签名候选包仍是版本号 3 的历史构建，不能对外提供。

## 本次改动

- 删除任务时清空对应的录制步骤、屏幕信息、截图和首页计数。另行新建或继续追加步骤的草稿保留，包括仍在使用的截图。
- 新录制的任务通过本地截图核对执行页面。请在亮屏解锁的目标页面先试运行。Android 7–10 每次执行前需授权屏幕共享。
- 内测版使用独立包名和签名。两个版本不共享任务、截图和系统授权，请避免同时启用相同任务。
- 2026-12-20（版本号 4）：开发者署名改为“大池科技”，反馈邮箱改为 `kafukwen@gmail.com`；应用内“隐私与权限说明”、随包资料、安装使用指南和下载站同步更新。签名证书不变，旧内测包（版本号 3）可直接覆盖升级。
- 隐私与权限说明更新日期改为 2026-12-20，并删去提及远控模块中音视频、ADB 或网络通信 SDK 的多余描述；本版本离线说明保留为“本版本不申请联网权限”。

## 构建和分发

在本机设置 `AUTOCLICK_BETA_SIGNING_FILE` 指向仓库外的内测签名配置。文件使用与 `autoclick/signing.properties.example` 相同的四个字段，密钥库使用绝对路径。保管好内测密钥库和配置的独立私密备份。后续内测更新必须使用同一证书并递增版本号。

```powershell
$env:AUTOCLICK_BETA_SIGNING_FILE = "$env:LOCALAPPDATA/AutoClick/beta-signing/signing.properties"
.\gradlew.bat :autoclick:assembleBeta :autoclick:lintBeta :autoclick:assembleRelease :autoclick:lintRelease
python -m unittest discover -s scripts/tests
python scripts/package_autoclick.py --beta --apk autoclick/build/outputs/apk/beta/autoclick-beta.apk --output build-artifacts/AutoClick-1.0.2-beta
```

分发脚本要求输出目录尚未存在。脚本核对包名和内测证书、权限、备份规则及 16 KiB 对齐，生成 APK、说明、校验文件和 ZIP。正式版使用原有发布证书，打包时省略 `--beta`。未签名候选包仅供后续签名，不能提供下载。

## 内测验收

按[试用说明](first-users.md)核对录制、试运行、手动停止和定时执行。在测试设备上删除已保存任务，确认首页返回“开始录制”，重启应用后无残留步骤。另录一份草稿后删除旧任务，确认新草稿图片完整、仍可继续录制。记录手机型号、系统版本、低电量模式、重启及权限撤销后的表现。

## 首次交付记录（2026-12-19，版本号 3，已归档）

- 版本号 3 的产物已归档到 `build-artifacts/archive/autoclick-102-build3/`，不再作为线上版本。
- 内测下载包（归档）：`build-artifacts/archive/autoclick-102-build3/AutoClick-1.0.2-beta.zip`（9,770,269 字节，SHA-256 `a77085cdea73417b0bd9906ec4736a61b2a72374aececa2f2a02a1ef37b9285b`）。
- 分发目录（归档）：`build-artifacts/archive/autoclick-102-build3/AutoClick-1.0.2-beta/`，内含 `AutoClick-1.0.2-beta-offline.apk`（11,055,975 字节，SHA-256 `2821e2a0e01b44fb8c501fb3d2e714aed34e072e3884e1640ba79a2b09758cfa`）、公钥证书、签名验证结果、包审计、说明文档和 `SHA256SUMS`。ZIP 内的文件与分发目录逐一一致。
- APK 与 ZIP 的单独校验文件：`build-artifacts/archive/autoclick-102-build3/AutoClick-1.0.2-beta-SHA256SUMS.txt`。
- 内测证书 SHA-256：`2c3e95f7449b5cd1b3b340cfde4feb9e5f510e9d9bc5378619df93fc7382c653`（CN=AutoClick Beta）。私钥和签名配置位于仓库外 `%LOCALAPPDATA%/AutoClick/beta-signing`，不在交付物中；请为它们保存独立备份。
- 正式同名候选包：`build-artifacts/candidates/AutoClick-1.0.2-release-unsigned.apk`（10,963,906 字节，SHA-256 `5dc5f47bafaac1207158e2ba1317b8fd2e34d981214126b74c83d709cfbaa6b6`）。本机缺少 1.0.1 发布密钥，尚未签名，不能提供给用户安装；找回原密钥后使用 `com.lumostech.autoclick` 发布证书签名，再以不带 `--beta` 的打包命令生成分发目录。

## 首次验证（2026-12-19，版本号 3）

- 最终构建成功：`:autoclick:assembleBeta :autoclick:assembleRelease :autoclick:lintBeta :autoclick:lintRelease` 等任务通过；Beta Lint 0 错误、40 条警告，Release Lint 0 错误、42 条警告。
- 单元测试 120 项通过（autoclick 102 项、accessibilityCore 18 项）；分发守卫测试 14 项通过。
- Android 16（API 36）x86_64 模拟器：最终内测 APK 安装、冷启动并显示权限引导页，可与原包名应用共存。
- 同源 debug 测试包在模拟器上重新运行 4 项删除回归测试，全部通过（56.4 秒）：删除已保存任务后首页恢复“开始录制”，本地录制数据与截图清空，重新创建后无草稿残留；继续录制的新草稿及其仍在使用的图片保留。
- `git diff --check` 通过。以上是构建、模拟器和静态包检查；本轮尚未进行真机、厂商省电策略、实际定时点击和从 1.0.1 覆盖升级的验收。

## 首次上线记录（2026-12-20 11:22，版本号 3，已被替换）

- 该版本已被 11:42 发布的版本号 4 替换；下架产物归档在 `build-artifacts/archive/autoclick-102-build3/AutoClick-1.0.2-beta-opub-v3.pyz`，服务端旧文件保存在下方备份目录。
- 公网下载页：<https://opub.cn/autoclick/>。手机访问同一地址或扫描页面上的“扫码下载”二维码。
- 2026-12-20 11:22（UTC+8）通过阿里云 ECS 管理连接上传 `AutoClick-1.0.2-beta-opub.pyz`（39,070,448 字节，SHA-256 `7903f7d118b4ccf65cd2a6670da20237ba2071bfb6cfd1dee5627516f82c3e09`），先执行只读预检，再执行 `--apply` 发布。
- 发布包在 `/var/www/dachitech/autoclick` 原子写入 13 个文件，共 41,550,062 字节；`opub.cn` 原首页哈希仍为 `2ba853c35f9fca6f2246821b4f88b3e189ead1a416588760e78db9aadd603ba5`，未被替换。Nginx 配置检查通过、服务运行正常，无暂存目录残留。服务端部署元数据备份位于 `/var/backups/opub-site/autoclick/20261220T032211Z-975b7b9d`。
- 公网逐文件校验：下载页、安装指南、隐私说明、样式、脚本、二维码及 1.0.2 内测和 1.0.1 历史版本的下载文件均返回 HTTP 200，SHA-256 与发布清单一致。内测 APK 为 `2821e2a0e01b44fb8c501fb3d2e714aed34e072e3884e1640ba79a2b09758cfa`（11,055,975 字节）。
- 真实浏览器在 1440、1024、768、390、320 宽度下验证通过：无脚本错误或横向溢出，扫码弹窗与安装指南、隐私说明导航可用；桌面端和移动端实际点击下载的 6 个文件哈希均与发布包一致。

## 当前交付记录（2026-12-20，版本号 4）

- 当前内测下载包：`build-artifacts/AutoClick-1.0.2-beta.zip`（9,770,130 字节，SHA-256 `17548babe713a5761c5d12f1682cf900bf2c580a767315a5c01b94fcad8e2c9c`）。
- 当前分发目录：`build-artifacts/AutoClick-1.0.2-beta/`，内含 `AutoClick-1.0.2-beta-offline.apk`（11,055,906 字节，SHA-256 `2a78773cf52e7a8f9e8318a7f0ae6350a533fd2a5cf70e001a23399820b56fcb`）、公钥证书、签名验证结果、包审计、说明文档和 `SHA256SUMS`。ZIP 内的文件与分发目录逐一一致。
- 当前 APK 与 ZIP 的单独校验文件：`build-artifacts/AutoClick-1.0.2-beta-SHA256SUMS.txt`（SHA-256 `6b0efb3681099032d540fa66c60dbee7b1cefbd58dc1250d48d0cf3d90a8f2e8`）。
- 内测证书 SHA-256 仍为 `2c3e95f7449b5cd1b3b340cfde4feb9e5f510e9d9bc5378619df93fc7382c653`（CN=AutoClick Beta）；APK 通过 v2 签名验证和 16 KiB 对齐检查。
- `release-audit.json` 已读取实际 APK：版本 `1.0.2-beta`、版本号 4、包名 `com.lumostech.autoclick.beta`、`publisher=大池科技`、`support_email=kafukwen@gmail.com`、`network_access=false`。编译后的资源表包含“大池科技”和 `kafukwen@gmail.com`，不再包含旧开发者名或旧邮箱。
- 随包 `隐私与权限说明.txt` 由实际 APK 中的说明和发布者资源生成，`试用与反馈.md` 来自更新后的 `docs/autoclick/first-users.md`；说明日期为 2026-12-20，已删除“远控模块”“音视频”“ADB”“网络通信 SDK”等与另一模块相关的多余表述，仅保留“本版本不申请联网权限”。
- 验证：版本号 4 的 `:autoclick:assembleBeta`、`:autoclick:lintBeta` 构建成功，Beta Lint 0 错误、40 条警告；直接以 JUnit Runner 执行 120 项单元测试通过（autoclick 102 项、accessibilityCore 18 项）；分发守卫测试 14 项通过；本地站点下载测试 3 项通过；本地浏览器在 1440、1024、768、390、320 宽度验证通过。
- 验证边界：本轮是署名、联系方式和说明文字更新，未在真机或新启动的模拟器上重跑界面；已核对编译进 APK 的字符串资源、内置说明全文以及发布包内容。

## 当前上线记录（2026-12-20 11:42，版本号 4）

- 公网地址仍为 <https://opub.cn/autoclick/>，页面版本标记为“版本 1.0.2-beta（4）”，展示的新 APK SHA-256 为 `2a78773cf52e7a8f9e8318a7f0ae6350a533fd2a5cf70e001a23399820b56fcb`。
- 2026-12-20 11:42（UTC+8，03:42:55Z）上传 `AutoClick-1.0.2-beta-opub.pyz`（39,069,400 字节，SHA-256 `ed25e0412e240d911ad62a564f32fec49834b691a10762ff5a34b3d8ce003794`），只读预检通过后执行 `--apply`。新发布 13 个文件、共 41,549,586 字节，替换 `/var/www/dachitech/autoclick` 中原先的版本号 3；服务端备份 `/var/backups/opub-site/autoclick/20261220T034255Z-7d3fe297/autoclick/` 保存旧 APK 和旧页面。原 `opub.cn` 首页 SHA-256 仍为 `2ba853c35f9fca6f2246821b4f88b3e189ead1a416588760e78db9aadd603ba5`，未改动；Nginx 配置检查通过、服务运行中，无暂存目录残留。
- 公网 13 个资源逐文件 HTTPS 校验全部 HTTP 200 且与新发布清单哈希一致；二维码解码仍为 `https://opub.cn/autoclick/`。下载页页脚、反馈邮箱字样和 `mailto:` 链接已改为“大池科技 / kafukwen@gmail.com”；使用指南页、隐私与权限说明页顶部同样显示“大池科技 / kafukwen@gmail.com”，两页及下载页均不再出现旧姓名或旧邮箱。
- 隐私与权限说明页在线显示“更新日期：2026 年 12 月 20 日”，第四部分仅保留“本版本不申请联网权限。”，页面中已无“远控模块”“音视频”“ADB”“网络通信 SDK”字样。
- 真实浏览器在 1440、1024、768、390、320 宽度验证通过：页面无脚本错误、无横向溢出；1440 和 390 宽度分别实际点击下载 6 个文件，文件哈希与本地发布包一致；扫码弹窗、安装指南与隐私说明导航正常。
