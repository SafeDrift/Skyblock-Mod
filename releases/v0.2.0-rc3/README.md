# The Safehouse 0.2.0-rc3 — Slayer refinement

Minecraft 26.3 / Fabric. Remove the previous Safehouse JAR and place the new
JAR in your mods folder; keep the existing Fabric/Kotlin dependencies. Use
`/safe`, `/safehouse` or `/safedriftqol`. Existing settings and HUD positions
are preserved. This is a client-only release candidate: no Ubuntu, data service,
Cloudflare, or Hypixel API key changes are required.

## Changes
- Keeps the fixed top-center anchor, downward expansion, inventory layering,
  and animated numeric health/bar.
- Suppresses generic phase transition / last-seen messages. Retains the main
  health and running clock across short hologram gaps.
- Confirmed boss death/cocoon drives the bar to zero, then hides or holds the
  cocoon status. Recognizes the documented cocoon chat and screen title.
- Full health on a confirmed initial Voidgloom hitshield; no assumed full
  health on mid-fight attachment. Preserves previous HP in later shields.
  Laser and hitshield are independent. Laser pose detection estimates an
  eight-second window and never starts purely from an HP threshold.
- Blaze: bright Lucide attunement icons, large names, numeric shield and eight
  notches. One shared attunement card above compact side-by-side Demonsplits.
- Recognizes the captured U+E01A cyan shuriken tag.
- Tarantula: small egg icons, individual ratios when readable, nearby
  standalone ratio association, and mini bars.
- Vampire: decimal hologram countdowns, Mania and Blood Ichor critical
  panels, individual compact secondary statuses, two-stage Impel,
  tracked Clotgoyle health, and a prominent tier-aware steak eligibility alert.
  Estimates the next Mania ring change only after repeated observed color
  pattern transitions. Twinclaws and laser estimates use observed elapsed
  encounter-timer rate; exact server-provided durations take precedence.
- New per-mechanic settings and simultaneous mechanic preview.
- `/safe slayerdebug` includes associated egg ratios, Clotgoyles, and recognized
  local HUD cues, strips your username and avoids global coordinates/tokens.

## Verification and limits
89 parser, animation, encounter and layout checks; 23 GuiLib DOM/layout checks;
2 unchanged production-backend contract tests. Compiles against Minecraft 26.3,
bytecode verification passed, exact base and packaged archive checked.
No live Minecraft/Hypixel session was run in the build environment.

The visible hologram countdowns are direct observations, not guarantees.
The optional laser / next ring / Twinclaws estimates need live retesting and
are explicitly marked "~". Ring changes estimate the next shift, not an exact
damage tick. Killer Spring shows its observed countdown; compression ratios
only appear if the server provides a recognizable ratio. No invented click
total. Clotgoyle counts say visible, not permanent deaths; a missing entity
does not prove death. Impel actions are read from available game HUD cues;
external overlay-only titles may require additional capture. A confirmed
terminal signal is required to force health to zero; an arbitrary disappear
does not prove a kill. Validate the new mechanics in-game before marking
this release stable.

## Rebuilding
This incremental source patch contains the RC1/RC2 foundation and RC3 changes
against the exact archived 0.1.16 client jar, SHA256:
9bd1b0cd50ad7e389172bcd526f32f7814411e61e54597746f3ffe0032840195.
The legacy public source alone does not reproduce this build. The unchanged
backend directory is included for reproducibility, not deployment.

`JAVA_HOME=/path/to/jdk25 bash rebuild.sh /path/to/The-Safehouse-26.3-0.1.16.jar`

The script pins its dependencies, verifies the base hash, compiles and patches
the exact baseline, executes the tests, and packages the client. Resources
include rasterized Lucide icons and their license. No real API keys or tokens
are included. Never commit an operational API key.
