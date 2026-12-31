# Time-NTP

一个基于 Python 的实时网络时间显示小工具：通过 NTP 同步标准时间，并结合本地单调时钟实现毫秒级平滑刷新。

## 功能特性

- **NTP 时间同步**：启动时向公共 NTP 服务器获取标准时间，并后台定时重新校准
- **毫秒级实时刷新**：结合本地单调时钟 `time.monotonic()` 推算当前时间，避免频繁请求网络
- **多服务器自动容错**：内置多个国内可靠 NTP 源，单个失败时自动切换下一个
- **轻量弹窗界面**：基于 Tkinter 实现置顶小窗口，实时显示 `YYYY-MM-DD HH:MM:SS.fff`
- **可打包为独立 EXE**：支持通过 PyInstaller 打包成单文件程序，发给他人免环境直接运行

## 界面预览

窗口会持续显示类似如下格式的实时时间：

```text
2026-12-31 12:34:56.789
NTP 源: ntp.aliyun.com
```

## 环境要求

- Python 3.8+
- 依赖库：`ntplib`
- 图形界面使用 Python 标准库 `tkinter`

## 快速开始

### 1. 创建并激活虚拟环境（可选）

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
```

### 2. 安装依赖

```powershell
pip install ntplib
```

### 3. 运行脚本

```powershell
python time.py
```

## 打包为 EXE

如果希望直接发给没有安装 Python 的电脑使用：

```powershell
pip install pyinstaller
pyinstaller -F -w time.py
```

参数说明：

- `-F`：打包为单个可执行文件
- `-w`：隐藏命令行黑框窗口

打包完成后，可执行文件位于：

```text
dist\time.exe
```

## NTP 服务器列表

脚本默认按顺序尝试以下服务器，取得一个可用响应后即停止当次同步：

| 服务器 | 说明 |
| --- | --- |
| `ntp.aliyun.com` | 阿里云公共 NTP，国内稳定首选 |
| `ntp.tencent.com` / `time1.cloud.tencent.com` | 腾讯云公共 NTP |
| `ntp.myhuaweicloud.com` | 华为云公共 NTP |
| `cn.pool.ntp.org` | NTP Pool 国内节点 |

## 工作原理

1. 启动后，后台线程请求 NTP 服务器，得到服务器时间相对本地时间的偏移量 `response.offset`
2. 记录同步瞬间的基准时间与本地 `time.monotonic()` 值
3. 界面主线程按固定间隔（默认 15ms）用单调时钟差值推算当前时间，精确显示到毫秒
4. 后台每 5 分钟重新同步一次，修正本地晶振漂移；同步失败时自动重试并切换服务器

## 常用配置

可在脚本顶部调整以下常量：

| 常量 | 默认值 | 说明 |
| --- | --- | --- |
| `NTP_SERVERS` | 见上文列表 | NTP 服务器地址列表 |
| `SYNC_INTERVAL` | `300` | 后台重新同步间隔（秒） |
| `UPDATE_MS` | `15` | 界面刷新间隔（毫秒） |

## 注意事项

- NTP 使用 **UDP 123 端口**，部分企业网或校园网可能限制该端口
- PyInstaller 打包的程序偶尔可能被杀毒软件误报，添加信任即可
- 打包后的单文件 EXE 体积通常较大（十几到几十 MB），属于正常现象

## 项目结构

```text
time/
├── time.py    # 主程序
├── README.md       # 项目说明
└── dist/           # 打包输出目录（打包后生成）
```

## 注

**此markdown为AI生成**

## License

MIT