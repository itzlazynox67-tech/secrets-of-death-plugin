# Secrets of Death evolution flow

The ritual is placed at the operator's chosen block location with `/ritual set`.
Players drop their genuine Secrets of Death book within five blocks. The first
offering is saved as an ItemStack escrow record before the dropped entity is
removed. **The player stays at the placed ritual: there is no teleport to a
separate trial world.** All five trials are designed to take place in and around
the ritual site, using temporary gameplay events and the existing terrain
rather than imported arenas, mazes, temples, or parkour builds.

When all five trial records are complete, the original book is returned to the
player. Dropping the returned, unevolved book into the ritual again creates the
evolved Secrets of Death book and unlocks BLOOD MOON.

## Replacement no-build trial design

1. **Trial of Blood** — complete a sequence of controlled combat waves spawned
   around the ritual; the wave manager cleans up remaining trial mobs when the
   session ends.
2. **Trial of Endurance** — remain within the ritual's marked radius and meet
   the timed endurance objective; leaving the area resets the active attempt.
3. **Trial of Sacrifice** — offer the configured rare materials directly at the
   ritual. The items are validated and escrowed before being consumed.
4. **Trial of Darkness** — complete a sequence of darkness phases at the ritual,
   responding to the ritual's cues without needing a maze or structure.
5. **Trial of the Warden** — survive the Warden-themed encounter at the ritual
   and satisfy its completion condition; it uses a bounded encounter area, not
   a separate arena build.

These are the replacement designs; the automatic objective listeners and
encounter logic are not yet installed. The progress framework still supports
five persistent records, and `/trial complete <player> secrets_of_death <1-5>`
remains an operator-only override until the real objectives are implemented.
Use `/ritual return <player>` for escrow recovery.

## Performance and world safety

The trial implementation must avoid block-by-block arena generation, chunk
force-loading, and unbounded mob spawning. Trial entities should be tagged to
their session, capped, and cleaned up at the end or on cancellation/restart.
