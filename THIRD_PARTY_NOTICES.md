# Third-party library notices

SafeDrift 0.1.5 uses GuiLib 0.12.18, published by SkyblockOverhaul / Saotzuri, under GNU LGPL-3.0-only. The original library is used without modification. Its own license copies, source contact, nested dependencies, and Inter font license are retained in its JAR. SafeDrift's own UI is original Kotlin and CSS.

- Upstream source: https://github.com/SkyblockOverhaul/SBO-GuiLib
- Matching binary: https://skyblockoverhaul.github.io/maven/net/sbo/guilib-26.3-fabric/0.12.18/guilib-26.3-fabric-0.12.18.jar
- Matching published source archive: https://skyblockoverhaul.github.io/maven/net/sbo/guilib-26.3-fabric/0.12.18/guilib-26.3-fabric-0.12.18-sources.jar
- License: https://www.gnu.org/licenses/lgpl-3.0.html ; GPL v3 text: https://www.gnu.org/licenses/gpl-3.0.html

GuiLib is dynamically loaded by Fabric as a separate nested mod, not merged into SafeDrift classes. To use a compatible modified library, make a copy of the SafeDrift JAR, open it as a ZIP archive, replace the GuiLib nested JAR at the path declared in its outer fabric.mod.json "jars" array (or remove that array entry and nested JAR and install the compatible GuiLib as a separate mod). SafeDrift does not restrict modifications to the library or reverse engineering for debugging such modifications. SafeDrift source/build instructions are available in this repository.

## Shard appearance metadata (0.1.8)
The data-only shard appearance seed was derived from NotEnoughUpdates-REPO (https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO), constants/attribute_shards.json and the corresponding exact item definitions. The extraction utility checks each identity and native model/texture reference. No copied rendered game assets, lore, or player profile identifiers are distributed. Minecraft resolves the native models and skin hashes through its own renderer.
