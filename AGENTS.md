# 仓库说明（贡献者与自动化代理）

塔斯汀每日自动签到的 Android 应用 + Windows token 提取工具。面向用户的安装与使用说明见 [README.md](README.md) 与 [docs/](docs/)，本文件只讲怎么改代码、怎么发版。

## 项目结构

- `android/` —— Android 7.0+ 应用。Java 源码在 `android/app/src/main/java/com/tastin/checkin/`，界面与资源在 `android/app/src/main/res/`，单元测试在 `android/app/src/test/java/com/tastin/checkin/`。
- `grab.c` + `qr_template.h` —— Windows token 提取器（Win32，直接读取微信小程序进程内存，不注入、不联网），编译产物为 `提取Token.exe`。
- `make_update.py` —— 由实际 APK 生成应用内更新清单 `update.json`（含 versionCode、apkUrl、SHA-256）。
- `README.md` —— 仓库门面：功能概览、使用流程、隐私说明。
- `docs/手机端使用说明.md` —— 手机端用户手册（唯一来源）。
- `docs/电脑抓取工具使用说明.md` —— 电脑端工具手册（唯一来源，打包工具 ZIP 时从这里复制）。
- `CHANGELOG.md` —— 面向用户的版本变更记录。
- `AGENTS.md` —— 本文件。

历史上曾有 `release/使用说明.md`、`release/电脑端抓取工具/使用说明.md`、`android/README.md`，内容与上面重复，已合并删除；分发产物（APK/EXE/ZIP）不入库。

## 开发环境

- Android 7.0+（`minSdk 24`），`compileSdk`/`targetSdk 34`，源码级别 Java 11
- 实测可用工具链：JDK 21 + Gradle 9.3.1 + AGP 8.7.3
- Gradle 会拒绝非 ASCII 工程路径，构建前把 `android/` 复制到纯英文目录（`android.overridePathCheck=true` 已在 `android/gradle.properties`，但仍建议英文路径）
- 签名配置只放在本机 `android/local.properties`，不进仓库

## 构建与验证

```powershell
# 构建（把源码复制到英文路径再构建）
robocopy ".\android" "C:\build-tastin\android" /E /XD build .gradle
cd C:\build-tastin\android
gradle.bat assembleRelease          # 输出 app/build/outputs/apk/release/app-release.apk（已签名）
gradle.bat testDebugUnitTest        # 单元测试
gradle.bat lintDebug                # 静态检查

# 辅助工具（在仓库根目录）
gcc -O2 -s -o 提取Token.exe grab.c
python -m py_compile make_update.py
```

提交前至少跑通 `assembleRelease` + `testDebugUnitTest`，并语法检查 `make_update.py`。

## 单元测试

`android/app/src/test/java/com/tastin/checkin/` 下有 5 个测试类，Robolectric 驱动：

- `UpdaterTest` —— 更新清单解析、SHA-256 校验、下载失败分支
- `ReminderSchedulerTest` —— 每日/延后闹钟登记、关闭后取消、诊断页测试通知、通知动作回写界面
- `ReminderTimesTest`、`CheckinCalendarDatesTest`、`CheckinCalendarTest` —— 时间计算与日历记录/补记逻辑

新增测试按 `<Class>Test.java` 命名放在同一目录。

需要手工验收的流程：扫码 token 解析、成功与失败签到、重启后闹钟恢复、失败重试、本地提醒通知与「延后/标记完成」、日历补记撤销、`update.json` 下载与 SHA-256 校验、覆盖安装升级。

## 版本与发版

`versionCode` 必须每次递增（否则老版本不会提示更新），`versionName` 与 tag 对齐。

```powershell
# 1. 改 android/app/build.gradle 的 versionCode / versionName
# 2. 构建出已签名 APK
# 3. 用实际 APK 生成清单（--url 必须是将要上传的 Release 附件地址）
python make_update.py --apk <APK路径> `
  --url https://github.com/syx-love-you/tastin-checkin/releases/download/vX.Y/tastin-checkin-X.Y.apk `
  --notes "<一句话更新说明>"
# 4. 提交文档 + 版本号 + update.json，打 tag 并推送
git add -A; git commit -m "chore(release): 发布 vX.Y（versionCode N）"; git tag -a vX.Y -m "Tastien vX.Y"
git push origin HEAD:main --tags
# 5. 建 Release 并上传附件（APK + 工具 ZIP，ZIP 里的说明取自 docs/电脑抓取工具使用说明.md）
gh release create vX.Y <APK路径> <ZIP路径> --title "Tastien vX.Y" --notes-file <说明.md>
```

发版后线上核对四项：

1. 按 `update.json` 里的 `apkUrl` 下载，比对 SHA-256 与清单一致
2. `https://raw.githubusercontent.com/syx-love-you/tastin-checkin/main/update.json` 返回 200 且为新版本号
3. jsDelivr 兜底地址（`cdn.jsdelivr.net/gh/...@main/update.json`）同样返回 200
4. 装上一版 → 覆盖安装新版成功（版本号递增、数据保留），应用内「检查更新」提示已是最新

## 签名（只在本机）

`android/local.properties`：

```properties
sdk.dir=<LOCAL_SDK_PATH>
TASTIN_KEYSTORE=keystore/release.jks
TASTIN_STORE_PASSWORD=<LOCAL_SECRET>
TASTIN_KEY_ALIAS=tastin
TASTIN_KEY_PASSWORD=<LOCAL_SECRET>
```

所有公开安装包必须用同一把 `release.jks`（当前证书 `SHA-256 = 40aac3f1db7289be33152e679cb0d080a622a7c1df32ecb1668af201c42ca856`）。签名一换，老用户就只能卸载重装。该 keystore 与口令必须离线备份。

## 代码风格

- Java 11，四空格缩进；包名小写，类 `PascalCase`，方法与字段 `camelCase`，常量 `UPPER_SNAKE_CASE`
- C 用四空格缩进、`snake_case` 命名，Win32 相关代码包在小函数里
- Python 遵循 PEP 8；XML 四空格缩进，资源名小写 `snake_case`
- 没有配置格式化工具，改代码时保持周边风格；用户可见文案用中文并与现有术语一致

## 提交与 PR

用 Conventional Commits，例如 `feat(android): add retry status`、`fix(grab): handle missing process`、`chore(release): 发布 v1.1（versionCode 10）`。一个提交只做一件事。

PR 需要写清行为变化、验证命令（构建/测试/手工检查项），涉及界面改动附截图。

## 安全与配置

以下内容既不提交也不外发：`config.json`、`二维码.html`、`android/local.properties`、`android/app/keystore/`、任何签名口令。它们包含账号凭证或签名私钥。

`update.json` 必须由实际发布的那个 APK 生成，`apkUrl` 与实际附件地址逐字一致；篡改清单或换签名会导致更新校验失败。电脑端工具的 `config.json`、`二维码.html` 是运行产物，用户用完应删除。
