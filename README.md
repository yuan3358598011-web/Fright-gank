# HoloSkirmish

开源、非致命、面向中国市场的增强现实红外对战系统框架（Tier-0 **MVP-0**）。  
通过手机端（对局主机 / 规则引擎 / 虚拟战术 HUD）、**940 nm 非相干红外**发射与受击面包板装置（ESP32-S3）、以及面向后续演进的轻量化 2D 仅己方可见 HUD 眼镜协议，跑通低延迟本地对战闭环。

> **安全与合规底线**：全程零实体发射物、零可见/红外激光器（仅 940 nm 红外 LED）、零 GMS 依赖、禁止高仿制式枪支外形 Mod。详见 [SAFETY.md](SAFETY.md)、[TRADEMARK.md](TRADEMARK.md) 与 [docs/compliance/COMPLIANCE_BOUNDARY_v3.md](docs/compliance/COMPLIANCE_BOUNDARY_v3.md)。

---

## 仓库目录结构

| 路径 | 内容 |
|---|---|
| `firmware/mvp0/` | ESP32-S3 单板双控固件（`BlasterController` / `HitRigController`、28-bit Fast-56kHz `HoloTag-v2.1`、`GearLink`、`40B TacticalHudFrame`、USB-CDC COBS + NimBLE 1.4.2）及 C++ 主机单元测试 |
| `mobile/` | Android-first KMP 核心模块（`:core:ports` / `:core:protocol` / `:core:domain` / `:core:data`，零 `android.*` / 零 GMS）与 Compose 战术大厅/HUD 应用（`:android-app`，含定制四角星断环准星图标） |
| `specs/` | 40 字节 `TacticalHudFrame` 跨端黄金测试向量（`TACTICAL_HUD_40B_GOLDEN.json`）与 Tier-0 手机 HUD 交互规范 |
| `docs/BREADBOARD_WIRING_GUIDE.md` | 2 人 2 套实付 ¥77 零焊面包板采购清单、GPIO 接线图与首日避雷检查单 |
| `docs/adr/` | 关键架构决策记录（`0001`–`0006`） |
| `docs/compliance/` | 中国法规调研、合规边界 v3、物理现实/玩家吐槽审查与 MVP-0 实测审计报告 |
| `docs/cad3d/` | Tier-1 `SPEAR-570 MK2` 外观定调参考图与人机工程规范 |
| `docs/hardware/` · `docs/glasses/` · `docs/mobile/` | 各分线设计规范、蓝图与里程碑计划 |
| `board/` | 跨模型协同契约（`CONTRACTS.md`）、`MVP0_GROWTH_SPINE.md` 与历史讨论归档 |

---

## 快速上手

### 1. 零焊双人面包板搭通（MVP-0，实付约 ¥77）
按 [docs/BREADBOARD_WIRING_GUIDE.md](docs/BREADBOARD_WIRING_GUIDE.md) 采购与接线；使用手机 OTG 或电脑 USB-C 供电（勿用低电流自动休眠充电宝）。

### 2. 运行固件 C++ 主机单元测试
```bash
make -C firmware/mvp0/test_host test
```

### 3. 运行 Android KMP / Compose 单测并打包 Debug APK
确保已配置 `mobile/local.properties`（`sdk.dir=/path/to/android-sdk`）或 `ANDROID_HOME`：
```bash
gradle -p mobile :core:protocol:jvmTest :core:domain:jvmTest :core:data:jvmTest :android-app:testDebugUnitTest :android-app:assembleDebug
```
产物路径：`mobile/android-app/build/outputs/apk/debug/android-app-debug.apk`。

---

## 开源协议与社区治理

依据 [ADR-0006](docs/adr/0006-dual-open-source-licensing-and-safety-policy.md)：
- **软件**（App、固件、跨端协议）：原版 `Apache-2.0`
- **硬件**（3D 模型、原理图、PCB）：原版 `CERN-OHL-S v2`
- **安全与商标治理**：仓库拒收制式仿枪外壳与突破眼部/声学/射频红线的 PR，详见 [SAFETY.md](SAFETY.md) 与 [TRADEMARK.md](TRADEMARK.md)。
