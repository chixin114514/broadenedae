# Broadened AE

一个 [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2) 的附属模组，把万能样板、多主产物、稳定概率配方、长整型下单和终端置顶收进一个包。

> 依赖 AE2 · 适用于 Minecraft 1.20.1 / Forge

## 关于

Broadened AE 整合了若干历史附属模组，面向 GTCEu / GTLCore 整合包场景，增强 AE2 的样板合成与终端体验。

## 特性

### 万能样板
一个 `broadenedae:universal_pattern` 物品编码后可展开为 AE 网络中的多个真实配方，按物理槽位逐一暴露给样板供应器。需要 GTCEu 加载时才启用。

### 多主产物
处理样板支持全部或可选的主产物槽位，副产物照常保留。

### 稳定概率配方
将 GTCEu 概率输出配方改写为按 LCM 缩放保证产出的批次，消除随机性。

### 长整型下单
AE 合成数量从 `int` 提升为 `long`，可配置开关。

### 兼容桥接
- **GTLCore** 样板缓存 —— 万能样板对接 GTL 样板缓存机器。
- **JEI** —— 万能样板配方与合成转移。
- **ExtendedAE+ (EAEP)** —— 矩阵上传兼容。

以上兼容均为可选，未安装对应模组时自动降级。

## 依赖

| 模组 | 是否必需 |
|------|----------|
| Applied Energistics 2 | 必需 |
| GTCEu、ldlib | 万能样板功能必需 |
| GTLCore | 可选 |
| JEI | 可选 |
| ExtendedAE、ExtendedAE+ | 可选 |

## 构建

```bash
./gradlew.bat build
```

产物位于 `build/libs/Broadened-AE-<version>.jar`。

AE2 与 GuideMe 的开发 jar 需放入 `libs/` 目录；GTCEu、ldlib、JEI 等兼容模组 jar 需放入 `compat-libs/` 目录，或通过 `-Pbroadenedae.compatModsDir=<mods 文件夹>` 指向 Minecraft 实例的 mods 目录。

## 许可证

[MIT](LICENSE)

## 鸣谢

感谢群友们持续的测试反馈和提议 —— 没有你们就没有这个模组。

同时感谢 Applied Energistics 2 团队 —— 没有 AE2 就没有这个附属。
