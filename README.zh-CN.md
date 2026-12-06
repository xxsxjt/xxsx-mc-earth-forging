[English](README.md) | [简体中文](README.zh-CN.md)

# 地球：锻造学 (Earth: Forging)

地球系列独立学科模组（NeoForge 26.1.2 / Java 25 / AGPL-3.0-only）。

## 定位与职责
- **核心边界**：`earth_core` 仅保留 `ForgingState` 数据组件、`ForgingCraftEngine` 纯数学内核与跨模组被动战斗/合成继承；全部主动打铁、炉火加热、合金融锻、淬火槽/自然水体淬火与回火磨砺玩法均独立归属本模组（`earth_forging`）。
- **工坊方块**：
  - `earth_forging:forge_hearth`（锻造火炉）：4 级炉温（未点燃 / 炭火 1260K / 鼓风 1480K / 烈焰 1720K），支持右键添煤/烈焰粉、潜行空手鼓风、持铁胚加热与回火。
  - `earth_forging:quench_trough`（淬火槽）：支持水、盐水、油、岩浆及跨学科灵泉（`spirit_spring`）、液态以太（`liquid_aether`）、圣水（`holy_water`）、谐振流体（`resonant_flux`）装填与直接淬火。
- **工坊器具**：
  - `earth_forging:forging_hammer`（锻造锤）：主/副手或快捷栏携行时降低冷作应力并提升分区锻打稳定性。
  - `earth_forging:smithing_tongs`（铁匠钳）：副手持握隔热并提升合金叠锻均匀度。
  - `earth_forging:whetstone`（磨刀石）：对已淬火/回火并冷却的坯件进行精磨去应力与开刃。
  - `earth_forging:alloy_billet`（合金锻胚）：标准可自由合金融锻的坯料，可锻打成剑、镐、斧并继承全部 `ForgingState`。
- **可选联动**：内置 `earth_lore` 锻造学（`FRG`）学科定义与 6 枚知识节点，以及对 Tetra / Tinkers' Construct / Create 的零强依赖软兼容描述。

## 治理与合规入口

- [NOTICE.md](./NOTICE.md) — 原创声明、公开规范来源与非官方关联说明
- [CONTRIBUTING.md](./CONTRIBUTING.md) — 贡献规范与双语文档同步约定
- [SECURITY.md](./SECURITY.md) — 安全政策与漏洞反馈方式
- [CHANGELOG.md](./CHANGELOG.md) — 版本变更记录
- [LICENSE](./LICENSE) — GNU AGPLv3 开源协议
