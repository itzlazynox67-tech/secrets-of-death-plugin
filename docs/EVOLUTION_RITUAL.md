# Ritual evolution trials

All five Secrets of Death evolution trials run at the operator-placed ritual. No separate world, arena schematic, maze, parkour build, or teleport is used. Players who have offered their Secrets of Death book begin by right-clicking a block within five blocks of the ritual.

## Trial sequence

1. **Trial of Blood** — defeat three small waves of ritual guardians (three mobs per wave). Only a maximum of three guardians are spawned for the active wave.
2. **Trial of Endurance** — remain within 16 blocks of the ritual for 60 seconds. Leaving the boundary resets only this attempt.
3. **Trial of Sacrifice** — drop 3 Diamonds and 2 Netherite Scraps within five blocks of the ritual. Accepted items are consumed by the ritual.
4. **Trial of Darkness** — answer three timed HIDE cues by pressing sneak while each cue is active. Missing a cue resets this attempt.
5. **Trial of the Warden** — defeat one named Warden's Echo (a single Ravager encounter) within the ritual boundary.

After each successful trial, the plugin saves that player's progress and displays the new total. Right-click the ritual to begin the next incomplete trial. On completion of all five, the original book is returned; offer it again to evolve Secrets of Death and unlock BLOOD MOON.

## Safety and performance behavior

- One active trial session per player; trial mobs are tagged and removed if the session ends, the player quits, or the player dies.
- Blood waves spawn only three mobs at a time; the Warden-themed finale uses one Ravager rather than a real Warden to avoid the heavier Warden AI/sensory behavior.
- No chunks are force-loaded and no structures or terrain are generated.
- Completed trial records persist in the plugin config across restarts.
- Admin override remains available: `/trial complete <player> secrets_of_death <1-5>`.

## Notes

The Endurance, Darkness, and Sacrifice trials use fixed defaults in this version. The Blood trial is three waves of three mobs. The Warden's Echo is intentionally a Ravager with a custom name; it is not a vanilla Warden.
