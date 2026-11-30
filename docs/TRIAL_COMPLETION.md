# Evolution trial progress and completion

The five Secrets of Death trials run at the placed ritual. The controller validates the objective for each active player before it records completion.

1. **Blood:** three waves of three ritual guardians; each wave must be cleared.
2. **Endurance:** remain within 16 blocks of the ritual for 60 seconds.
3. **Sacrifice:** offer 3 Diamonds and 2 Netherite Scraps within five blocks of the ritual.
4. **Darkness:** answer all three timed HIDE cues by sneaking during each cue.
5. **Wardens:** defeat both actual Wardens spawned for the final encounter while remaining inside the ritual boundary.

Progress is stored under `trials.progress.<player-uuid>.<artifact-id>.<trial-number>` and saved immediately.

Admin commands:
- `/trial status <player> <artifact>`
- `/trial complete <player> <artifact> <1-5>` (operator override)
- `/trial reset <player> <artifact>`

No separate trial world, build, maze, parkour course, or teleport is used.
