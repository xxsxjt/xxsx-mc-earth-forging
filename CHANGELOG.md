# Changelog

## [0.6.0] - 2026-12-09
### Visual & 3D Model Overhaul
- Replaced all flat `cube_all` blocks with sculpted multi-part 3D JSON models (`forge_hearth`, `bellows_block`, `smithing_anvil_station`, `quench_trough` x5 media, `grindstone_wheel`), non-occluding `VoxelShape`s, and `HORIZONTAL_FACING` rotation.
- Hand-redrew all 10 item textures and custom block face textures in Vanilla+ JAPPA 16x16 pixel art (visually verified).
- Aligned 3D BlockEntityRenderer item resting coordinates flush onto sculpted hearth firebars, steel anvil face, recessed quench fluid, and sandstone wheel.
### Gameplay Depth
- Interactive directional `bellows_block` now delivers an instant `+150 K` workpiece thermal surge + flame/lava burst into adjacent Forge Hearths.
- Universal forged weapon traits: Damascus Longsword, Damascus War Pick (armor-shredding bonus), and forge-hardened vanilla weapons gain quenched combat traits (lava ignition, holy-water undead smite, arcane resonance slowness, low-stress steel spark & harmonic ring) plus universal pommel balancing.


All notable changes to `xxsx-mc-earth-forging` are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- Standardized bilingual documentation (`README.md` + `README.zh-CN.md`) and repository governance files (`NOTICE.md`, `CONTRIBUTING.md`, `SECURITY.md`, `CHANGELOG.md`).
- Baseline summary: 地球：锻造学 (Earth: Forging) — 地球系列独立锻造与冶金学科模组 (NeoForge 26.1.2 / AGPL-3.0).
