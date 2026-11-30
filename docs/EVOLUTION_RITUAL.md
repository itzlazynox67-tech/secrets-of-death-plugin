# Ritual evolution trials

All five Secrets of Death evolution trials run at the operator-placed ritual. No separate world, arena schematic, maze, parkour build, or teleport is used. After offering the Secrets of Death book, right-click a block within five blocks of the ritual to start the next incomplete trial.

## Trial sequence

1. **Trial of Blood** — defeat three waves of ritual guardians, three mobs per wave.
2. **Trial of Endurance** — remain within 16 blocks of the ritual for 60 seconds. Leaving the boundary resets only this attempt.
3. **Trial of Sacrifice** — drop 3 Diamonds and 2 Netherite Scraps within five blocks of the ritual. The ritual consumes the accepted amounts.
4. **Trial of Darkness** — answer three timed HIDE cues by pressing sneak while each cue is active. Missing a cue resets this attempt.
5. **Trial of the Wardens** — defeat **two actual Wardens** inside the 16-block ritual boundary. Both must be defeated to complete the trial.

After each successful trial, the plugin saves that player's progress and displays the new total. Right-click the ritual to begin the next incomplete trial. On completion of all five, the original book is returned; offer it again to evolve Secrets of Death and unlock BLOOD MOON.

## Safety and performance behavior

- One active trial session per player; trial mobs are tagged and removed if the session ends, the player quits, or the player dies.
- Blood spawns only three guardians per wave. The final trial spawns exactly two Wardens and no additional waves.
- No chunks are force-loaded and no structures or terrain are generated.
- Completed trial records persist in the plugin config across restarts.
- Admin override remains available: `/trial complete <player> secrets_of_death <1-5>`.

## Book appearance

The evolved book uses its own item model and a darkened crimson texture. The unevolved book keeps its original appearance.
