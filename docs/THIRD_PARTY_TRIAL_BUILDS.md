# Third-party trial build credits

This file records third-party Minecraft builds selected for the Artifacts trial grounds.
The source pages identify these schematics as free and licensed under Creative Commons
Attribution 4.0 International (CC BY 4.0). The license permits sharing and adaptation,
including commercial use, provided attribution is retained.

## Selected builds

| Build | Creator | Intended use | Source |
|---|---|---|---|
| Ultimate Trial Chamber Survival Base | BuildSchem | Main dungeon / trial-hall reference | https://www.schemcraft.com/schematics/ultimate-trial-chamber-survival-base |
| Ultimate Nether Portal Sword Temple Survival Base | BuildSchem | Dark portal and ritual landmark | https://www.schemcraft.com/schematics/ultimate-nether-portal-sword-temple-survival-base |
| Ultimate Greek Temple Survival Base | BuildSchem | Ancient ceremonial temple | https://www.schemcraft.com/schematics/ultimate-greek-temple-survival-base |
| Ultimate Enchanted Wizard Tower Survival Base | BuildSchem | Tower landmark / navigation point | https://www.schemcraft.com/schematics/ultimate-enchanted-wizard-tower-survival-base |

## Required attribution

Builds by **BuildSchem**, sourced from SchemCraft, licensed under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

If these builds are modified, the release notes must say that changes were made.
Do not remove this credit when the schematics are installed into a server world or
redistributed with the plugin.

## Import status

**Credits and candidate selection recorded; schematic binaries are not yet bundled.**

The source pages expose ZIP downloads, but the download endpoint could not be retrieved
in this environment. No placeholder or invented schematic files are included. The actual
schematic files must be obtained and validated before they can be embedded, converted to
Paper structure files, or automatically pasted into a trial world.

## Technical integration requirements

The selected files are Sponge/WorldEdit schematics. The plugin currently has no
schematic-pasting dependency or trial-world build installer. Before enabling automatic
placement, the project must add a compatible schematic reader/paster (or convert the
validated structures to Minecraft structure NBT), define safe placement coordinates,
and paste them in bounded batches to avoid server lag.

The Trial Chamber listing targets Java 1.21+; the Nether Portal Temple targets Java 1.20+;
the Greek Temple and Wizard Tower target Java 1.16+. All four need validation against
the server's actual Paper/Minecraft version before use.
