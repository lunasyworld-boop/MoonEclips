# MoonProtect

A MoonEclips protection plugin for Paper servers.

## Compatibility strategy

The requested range is Minecraft Java 1.12.2 through the newest supported release. A single binary is not assumed to work across this range. The project is split into:
- `moonprotect-common`: Java 8-compatible domain logic and persistence contracts.
- `moonprotect-legacy`: adapter for 1.12.2-era Bukkit/Paper APIs.
- `moonprotect-modern`: adapter for modern Paper APIs.

Each adapter produces its own plugin JAR. The modern API baseline is a build property and must be advanced as new Minecraft/Paper releases are verified.

## Agreed gameplay specification

### Claim blocks and cube sizes

| Block | Cubic dimensions |
|---|---:|
| Iron block | 5x5x5 |
| Gold block | 7x7x7 |
| Diamond block | 10x10x10 |
| Emerald block | 15x15x15 |
| Netherite block | 20x20x20 |

- A player may own at most five claims total, regardless of block type.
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
- Netherite claim blocks cannot be destroyed by explosions.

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

Initial repository scaffold. Claim logic, persistence, GUI, animations, explosion handling, and in-game tests are still being implemented.
