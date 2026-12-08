# MoonProtect

A MoonEclips protection plugin for Paper servers.

## Compatibility strategy

The requested range is Minecraft Java 1.12.2 through the newest supported release. A single binary is not assumed to work across this range. The project is split into:
- `moonprotect-common`: Java 8-compatible domain logic and persistence contracts.
- `moonprotect-legacy`: adapter for 1.12.2-era Bukkit/Paper APIs, emitting Java 8-compatible bytecode.
- `moonprotect-modern`: adapter for current Paper APIs, compiled for the current server Java runtime.

Paper's current documentation lists Java 25 for 26.1+ and Java 21 for 1.20-1.21.11. The modern adapter tracks the current Paper API line; the legacy adapter remains separate. See the [Paper runtime requirements](https://docs.papermc.io/paper/getting-started/).

Each adapter produces its own plugin JAR. Compatibility is not considered verified until the corresponding CI matrix and in-game tests pass.

## Agreed gameplay specification

### Claim blocks and cube sizes

| Block | Cubic dimensions |
|---|---:|
| Iron block | 5x5x5 |
| Gold block | 7x7x7 |
| Diamond block | 10x10x10 |
| Emerald block | 15x15x15 |
| Netherite block (modern) / emerald ore (1.12.2 substitute) | 20x20x20 |

- A player may own at most five claims total, regardless of block type or dimension.
- Claims may touch but must never overlap.
- Claims work in the Overworld, Nether, and End.
- The placed block anchors the claim.
- Removing the claim block removes the claim and releases the area.
- PvP is enabled by default; per-member PvP permission is configurable.
- Friends are unlimited and are managed through `/pr`.
- The `/pr` GUI supports adding/removing members and individual permissions for building, breaking, containers, doors/mechanisms, entity interactions, and PvP.

### Explosions

- Iron, gold, and diamond claim blocks can be destroyed by creeper explosions.
- Emerald claims have ten points of blast durability. Durability is persistent, cannot be repaired, and cannot be reset by moving/replacing the block.
- Netherite claim blocks cannot be destroyed by explosions. On Minecraft 1.12.2, emerald ore is used as the visual/material substitute for the unavailable netherite block; it retains the same 20x20x20 tier and protection rules.

### Netherite maintenance

- Right-clicking the netherite claim block opens its maintenance GUI.
- One netherite scrap provides one hour of protection.
- Any amount may be deposited.
- Protection time is consumed continuously, including while the owner is offline.
- When the stored time reaches zero, the claim begins its one-hour decay period. It loses one stage every ten minutes and is removed after one hour without maintenance.

### Visual identity

- MoonEclips dark purple / black / magenta visual style.
- First `/pr` opening per session plays the MoonEclips intro.
- Later openings use a short smooth menu reveal without the full intro.
- Sounds are used for opening, navigation, success, errors, and claim removal.
- The intro and sounds should be configurable.

### Future integration

TeamClans compatibility is planned through an integration interface; TeamClans is not a dependency for the initial release.

## Build

Run `mvn -U clean package` from this directory. The produced JARs are adapter-specific. Compatibility is not considered verified until the corresponding CI matrix and in-game tests pass.

## Status

Early development build. Shared claim geometry, tier definitions, member permission model, claim limit/overlap registry, and initial 1.12.2/current-Paper event adapters are present. Claims are now stored in a shared dependency-free flat-file repository (`plugins/MoonProtect/claims.db`) and loaded on startup; claim creation and anchor removal are persisted immediately. If stored data cannot be loaded safely, the plugin disables itself rather than silently starting without protection. The `/pr` GUI, complete member management, PvP rules, emerald blast durability, netherite maintenance/decay, and complete explosion-tier behavior are still pending. CI compilation does not replace in-game testing.
