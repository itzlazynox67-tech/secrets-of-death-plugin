# Secrets of Death evolution flow

The ritual is placed at the operator's chosen block location with `/ritual set`.
Players drop their genuine Secrets of Death book within five blocks. The first
offering is saved as an ItemStack escrow record before the dropped entity is
removed. The player is sent to the generated `evolution_trials` flat world;
the book remains stored across disconnects and restarts.

Trial progress is stored per player and artifact ID. When all five records are
complete, the original book is returned and the player is sent to their saved
return location. Dropping the returned, unevolved book into the ritual again
creates the evolved Secrets of Death book and unlocks BLOOD MOON.

## Current implementation boundary

The state machine, escrow, return, second offering, and a safe arrival platform
are implemented. The five designed trial objectives and imported licensed arena
schematics are NOT yet installed. Until those objective listeners and structures
are added, operators can record verified trial completions with
`/trial complete <player> secrets_of_death <1-5>`. This is an admin override,
not an automatic trial challenge. Use `/ritual return <player>` for recovery.
