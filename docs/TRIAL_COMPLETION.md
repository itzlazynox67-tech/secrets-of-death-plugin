# Evolution trial progress and completion

## Five trial objectives

1. **Blood:** the trial controller must verify that every configured enemy wave has been cleared.
2. **Endurance:** the controller must verify the required course checkpoints in order and then the finish marker.
3. **Sacrifice:** the controller must verify every required offering was deposited at the assigned altar.
4. **Darkness:** the controller must verify the required maze checkpoints in order and then the exit.
5. **Warden:** the controller must verify the Warden encounter objective and the arena's completion marker.

A finish marker alone must never award completion. Objective state belongs to the active player's UUID and artifact ID.

## Persistent progress manager

`TrialProgressManager` stores completed trial numbers in the plugin config under
`trials.progress.<player-uuid>.<artifact-id>.<trial-number>`. It saves immediately,
so progress survives disconnects and server restarts. It exposes `completeTrial`,
`isComplete`, `getCompletedCount`, and `reset` for the future world-specific
objective listeners.

Admin commands:
- `/trial status <player> <artifact>`
- `/trial complete <player> <artifact> <1-5>` (manual override)
- `/trial reset <player> <artifact>`

## Current implementation boundary

This commit adds persistent progress storage and administrative inspection/override.
It does **not** claim the five trial arenas, objective listeners, session teleporting,
or dimension/world generation are implemented. The actual automatic detectors must
be connected to the built trial areas before players can complete trials naturally.
In particular, each trial listener must validate its full objective before calling
`completeTrial`; do not wire a generic pressure plate or exit region directly to it.
