# Tools For Project Developing written in Clojure (`tcl`)

一个使用 Clojure + GraalVM Native Image 编写的跨平台项目开发工具集合。

## 特性

- **命令行工具**：提供 `list`、`rm`、`kill`、`eol`、`ocr`、`clone`、`new`、`config` 等常用开发命令。
- **跨平台包管理**：`pkg` 命令在 Windows 上封装 Scoop，在 macOS / Linux 上封装 Homebrew。
- **实用工具**：支持 Git 浅克隆、图像处理、本地 Tesseract / 在线视觉大模型 OCR、JetBrains 路径修改等。
- **原生单文件构建**：通过 GraalVM `native-image` 编译为各平台原生二进制 `tcl`。

## 快速开始

### 前置条件

- [Clojure CLI](https://clojure.org/guides/getting_started)
- JDK 21（若需编译原生二进制，请安装 GraalVM 21 与 `native-image`）

### 运行（JVM 模式）

因项目包含 `src/main/java/jna/TclLib.java`，首次运行或测试前请先编译 Java 接口：

```bash
clojure -T:build compile-java
clojure -M -m cmd.core --help
```

> 若通过 `java -jar` 或 `native-image` 运行，构建流程会自动完成 Java 编译。

### 运行单元测试

```bash
clojure -T:build compile-java
clojure -M:test
```

## CLI 用法

全局参数：

- `-v`, `--version`, `version`：查看当前版本
- `-h`, `--help`, `help`：查看总帮助或子命令帮助（`tcl <command> --help`）

### 子命令一览

| 命令 | 说明 | 示例 |
| :--- | :--- | :--- |
| `new` | 创建 Clojure 项目脚手架（优先使用内置模板，支持离线） | `tcl new my-app -g com.example -j 21` |
| `config` | 查看或管理配置（`path` / `init` / `get` / `set`） | `tcl config init`、`tcl config set gitProxy https://...` |
| `list` | 表格化列出当前目录文件（支持排序与隐藏文件） | `tcl list -a --size-desc` |
| `rm` | 递归删除文件或目录 | `tcl rm target tmp` |
| `kill` | 终止进程 | `tcl kill <pid-or-name>` |
| `port` | 查看或结束占用 TCP 端口的进程 | `tcl port 8080`、`tcl port kill 8080` |
| `clip` | 跨平台系统剪贴板读写 | `echo hi \| tcl clip copy`、`tcl clip paste` |
| `eol` | 批量转换文件换行符（LF / CRLF） | `tcl eol -t LF -x clj src` |
| `ocr` | 截图或指定图片识别文字（Tesseract / Ollama / OpenAI 兼容） | `tcl ocr ./shot.png -t openai -o` |
| `clone` | 克隆 Git 仓库（支持 `.tclrc` 中的 `:gitProxy`） | `tcl clone https://github.com/user/repo.git` |
| `pkg` | 跨平台包管理（Windows: Scoop，macOS/Linux: Homebrew） | `tcl pkg -si`、`tcl pkg -i jq`、`tcl pkg -l` |
| `plugin` | 发现并管理外部扩展插件（`tcl-<name>`） | `tcl plugin list`、`tcl plugin path` |
| `completion` | 生成 Shell 自动补全脚本（Bash / Zsh / PowerShell） | `tcl completion zsh` |
| `upgrade` | 检查或更新 GitHub Release 最新二进制 | `tcl upgrade --check`、`tcl upgrade` |
| `cjp` | 修改 JetBrains `idea.properties` 数据目录（需 `JETBRAINS_HOME`） | `tcl cjp` |
| `debug` | 开启或关闭调试日志 | `tcl debug enabled` / `tcl debug disabled` |

### 外部动态插件（`tcl plugin`）

无需重新编译主程序即可扩展 `tcl`：

1. 将可执行脚本（如 `tcl-hello`）或 Babashka 脚本（`tcl-hello.bb`）放入 `tcl plugin path` 目录（默认 `~/.tools-clj/plugins`）或 `PATH` 中任意目录（Windows 支持 `.exe`/`.cmd`/`.bat`/`.ps1`/`.bb`）。
2. 运行 `tcl plugin list` 查看已发现的插件。
3. 直接以 `tcl hello [args...]` 调用即可透传参数与退出码。

### Shell 自动补全（`tcl completion`）

- **Bash**（加入 `~/.bashrc`）：`eval "$(tcl completion bash)"`
- **Zsh**（加入 `~/.zshrc`）：`eval "$(tcl completion zsh)"`
- **PowerShell**（加入 `$PROFILE`）：`tcl completion powershell | Out-String | Invoke-Expression`

## 配置文件（`.tclrc`）

配置默认位于 `~/.tools-clj/.tclrc`（可通过环境变量 `TOOLS_CLJ_HOME` 覆盖，或运行 `tcl config path` 查看）。

运行 `tcl config init` 可生成默认配置：

```json
{
  "debug": false,
  "filenameMaxWidth": 70,
  "gitProxy": "",
  "modelType": "ollama",
  "baseUrl": "http://127.0.0.1:11434",
  "modelName": "qwen2.5vl:3b",
  "apiKey": "",
  "tesseractPath": "tesseract",
  "snipExecPath": "snipaste",
  "upgradeRepo": "leejoker/tools-clj"
}
```

常用配置项说明：

- `gitProxy`：可选的 Git 下载代理前缀（为空时直连）。
- `modelType`：`ocr` 使用的默认后端，可选 `ollama` / `openai`（或通过 `-t local` 使用本地 Tesseract）。
- `apiKey`：OpenAI / DeepSeek 等兼容接口的 Bearer Token（也支持环境变量 `OPENAI_API_KEY` / `DEEPSEEK_API_KEY`）。
- `templateBaseUrl`：可选，使用 `tcl new --remote` 时的远程模板基准地址。
- `upgradeRepo`：`tcl upgrade` 检查 GitHub Releases 的仓库（默认 `leejoker/tools-clj`）。

## 构建原生二进制

- **Linux x86_64**：
  ```bash
  ./scripts/compile
  ```
- **macOS arm64**：
  ```bash
  ./scripts/compile_darwin
  ```
- **Windows x64**：
  ```cmd
  scripts\compile.bat
  ```

构建产物输出在 `bin/tcl`（Windows 为 `bin\tcl.exe`）。

### 构建 `libclipbrd`

剪贴板本地库使用 Pascal 开发，位于 `extra/libclipbrd/`，可安装 Lazarus 进行编译。

### UPX 压缩说明

[upx compress fix](https://github.com/upx/upx/issues/670#issuecomment-2869306660)

## 清理

```bash
./scripts/clean
```

## 许可证

本项目采用 MIT 许可证。详情请查看 [LICENSE](LICENSE) 文件。
