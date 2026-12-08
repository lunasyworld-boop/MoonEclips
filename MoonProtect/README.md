# MoonProtect

MoonEclips claim-protection plugin for Bukkit/Paper servers.

## Target and compatibility
- Primary target: Paper 1.21.4.
- Compatibility goal: Minecraft Java servers from 1.12.2 through the newest supported release.
- Packaging: one plugin JAR, not separate legacy/modern JARs.
- Runtime strategy: compile against the 1.12.2 Bukkit API and Java 8 bytecode, use only API calls available in that baseline, and detect server-specific material names at runtime.

The wide compatibility range is a target, not a verified guarantee yet. Each supported server family still needs startup and gameplay tests. Paper 1.21.4 requires its supported Java runtime; Java 8 bytecode in the plugin does not mean the server itself can run on Java 8.

On 1.12.2, Netherite does not exist, so emerald ore is the fifth-tier substitute. On 1.21.4, the actual netherite block is used.

## Claim blocks and cube sizes
| Block | Cubic dimensions |
|---|---:|
| Iron block | 5x5x5 |
| Gold block | 7x7x7 |
| Diamond block | 10x10x10 |
| Emerald block | 15x15x15 |
| Netherite block (emerald ore substitute on 1.12.2) | 20x20x20 |

- Maximum five claims per player.
- Claims may touch but cannot overlap.
- Claims work in the Overworld, Nether, and End.
- The placed block anchors the claim; removing the anchor removes the claim and releases the area.
- PvP is enabled by default; per-member PvP permission is configurable.
- Unlimited friends.
- The /pr GUI is intended for members and individual permissions: building, breaking, containers, doors/mechanisms, entity interactions, and PvP.

## Explosions
- Iron, gold, and diamond claim blocks can be destroyed by creeper explosions.
- Emerald claims have ten blast-durability points. Durability is persistent, cannot be repaired, and cannot be reset by moving/replacing the block.
- Netherite claims are explosion-proof. The 1.12.2 emerald-ore substitute keeps the same tier rules.

## Netherite maintenance
- Right-clicking the netherite claim block opens its maintenance GUI.
- One netherite scrap provides one hour of protection; deposits are unlimited.
- Protection time is consumed continuously, including while the owner is offline.
- At zero time, the claim begins a one-hour decay period: one stage is lost every ten minutes, and the claim is removed after one hour without maintenance.

## Visual identity
- MoonEclips dark purple, black, and magenta style.
- First /pr opening per session has the MoonEclips intro; later openings use a short smooth menu reveal.
- Sounds for opening, navigation, success, errors, and claim removal; sound settings are configurable.

## Future integration
TeamClans integration is planned through an optional integration interface. TeamClans is not required for the initial plugin.

## Build
Run mvn -U clean package from MoonProtect/. The single installable plugin JAR is produced in legacy/target/moonprotect-0.1.0-b.jar.
GitHub Actions builds this single artifact. CI compilation is not a substitute for in-game tests on each supported server version.

## Current development status
Early beta. Shared claim geometry, tier definitions, member permission model, claim limit/overlap registry, initial event protection, and flat-file persistence are present. Claim data is stored in plugins/MoonProtect/claims.db. If stored data cannot be loaded safely, the plugin disables itself instead of starting without protection.

Still incomplete: the /pr GUI and intro, full member/permission management, PvP enforcement, emerald blast durability, netherite scrap maintenance and offline decay, and tier-specific explosion behavior. No completed in-game verification is claimed yet.