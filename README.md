[English](README.md) | [简体中文](README.zh-CN.md)

# Earth: Forging (`earth_forging`)

Standalone **metallurgy and blacksmithing** discipline mod for the Earth series (Minecraft `26.1.2` / NeoForge `26.1.2.124` / Java `25` / `AGPL-3.0-only`).

## Scope & Responsibilities

- **Core Boundary**: `earth_core` retains only the `ForgingState` data component, `ForgingCraftEngine` pure-physics kernel, and passive cross-mod combat/crafting inheritance. All active blacksmithing gameplay—hearth heating, alloy forge-welding, trough/natural-water quenching, and tempering/honing—belongs to `earth_forging`.
- **Workshop Blocks**:
  - `earth_forging:forge_hearth` (Forge Hearth): 4 temperature tiers (Unlit / Charcoal 1260K / Bellows 1480K / Blaze 1720K) with right-click coal/blaze-powder fueling, crouch bare-hand bellows pumping, and billet heating/tempering.
  - `earth_forging:quench_trough` (Quench Trough): Supports water, brine, oil, lava, and cross-discipline fluids (`spirit_spring`, `liquid_aether`, `holy_water`, `resonant_flux`) for direct quenching.
- **Workshop Tools**:
  - `earth_forging:forging_hammer`: Reduces cold-work stress and improves zonal hammering stability when held or carried in the hotbar.
  - `earth_forging:smithing_tongs`: Off-hand heat insulation and improved alloy fold uniformity.
  - `earth_forging:whetstone`: Relieves residual stress and hones quenched/tempered cooled billets.
  - `earth_forging:alloy_billet`: Standard freeform alloy billet forgeable into swords, pickaxes, and axes with full `ForgingState` inheritance.
- **Optional Integrations**: Includes the `FRG` (Forging) discipline and 6 knowledge nodes for `earth_lore`, plus zero-hard-dependency soft compatibility profiles for Tetra, Tinkers' Construct, and Create.

## Governance & Compliance

- [NOTICE.md](./NOTICE.md) — Original authorship, public API/format references & non-affiliation notice
- [CONTRIBUTING.md](./CONTRIBUTING.md) — Contribution & bilingual documentation guidelines
- [SECURITY.md](./SECURITY.md) — Security policy & issue reporting
- [CHANGELOG.md](./CHANGELOG.md) — Version history
- [LICENSE](./LICENSE) — GNU AGPLv3
