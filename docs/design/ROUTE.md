# UNALLOCATED — the route

What the player does, in order, and what is on screen while they do it. The story behind it is in [LORE.md](LORE.md).
`Route.java` works the step out every tick from what the player has done, so dying, leaving, falling or skipping ahead
can only land on a valid step.

## Accepted when

A player who knew nothing reaches an ending and can then say, unprompted and without guessing: what a model is, who the
Reclaimer is, why it holds people, what a command is and why the dead can give one, what the other copy of the server is
and why it is rotten, what each of the two choices did. Reaching an ending is not enough. Hints are not how they learn
it: things they see and read are.

## Rules

- No word before the moment that shows what it means.
- Nothing on screen says what to do while the player is getting somewhere. A player who is not gets, in this order and
  minutes apart: the goal, then where it is, then (only to the dead) the exact command. "I'm stuck" in the pause menu gives
  the next one at once and puts the player back on open ground: Noor's house, or from inside the mine its mouth. The
  console answers what it does not understand with one word: `help`.
- The hints count the world's time, not the clock's. Before Noor's house (`ROAD`), between it and the mine (`MINE`) and
  inside the mine (`END`) there is one way on: goal at 1 minute, arrow at 2, command at 3. Reading the files and `ps`
  get 1.5, 2.5 and 3.5; stopping it and choosing get seconds; the rest 2, 3.5 and 5.
- A sign that faces the spawn names Noor's house and points straight on. Noor's message says her diary is there.
- A house with an upper floor has stairs, never a ladder through a hole.
- No screen holds more than a few lines.
- Every death has someone visible who kills.
- No soft locks. The console never needs knowledge from outside the game.
- Books lie on tables or in chests and are picked up; nothing is read from a lectern. There is one copy of each.
- Nothing in the town is left lying for no reason: no beds in the open, no open stores.
- The town, the mine and the rotten copy cannot be broken or built in. The game is survival. The one thing that can be
  put down is a candle, to mark the way; in the repeating stretch of the mine it appears in every copy.
- What each of the two choices will do is read before choosing, in Noor's file and again beside the choice.

## Steps

| # | Step | What happens | Goal, shown only when lost |
|---|------|--------------|----------------------------|
| 0 | Agreement and message | The data agreement, one button, a line that leaks through it; Noor's message on three cards; the friends' server in the list | — |
| 1 | `ROAD` | The town the four friends built: houses to enter with their things, two towers, farms with animals, a trail of meat into the arena, three stones that take candles. Three of them are "online"; nobody is there. Steps go past behind | Find Noor's house |
| 2 | `DIARY` | Noor's short diary, on her table. A book on a table in each other house; the player's own says why the server is still on; Noor's chest holds her spare candles. Inside a friend's house, once, a face at the window | Read Noor's diary |
| 3 | (no step) | Only after the diary, away from her house: a figure far off among trees, somewhere else each time; through the spyglass it is nearer; the third look, it is on you, with your face | — |
| 4 | `MINE`, `END` | Lit candles lead from Noor's back door; the shared mine; the same candles again, and one more behind; the floor opens and closes over you | Go down the mine |
| 5 | `OUT`, `WHO` | The same town, badly copied: squares of world missing or out of place, lost textures, now and then a square changes behind you. Kai digs and repeats one sentence; Zuri calls for him; Noor stands behind her own house, about to go. Your double stands in the road, turns, comes and kills you | Get out / find your friends |
| 6 | death screen | The ordinary death menu, plus one button that looks like a fault: «De acuerdo». Respawn brings you back to life; the odd button leaves you dead | — |
| 7 | `RETURN` (alive again) | A bed: the double is there when you close your eyes | Sleep in a bed |
| 8 | `FILES` (dead) | The chat answers. `help`, then four numbered files: what it is, its three orders, its records, Noor's note | Type in the chat / read the files |
| 9 | `PROCESS` | `ps` shows what runs. Once the four files are read, it comes down, leaving time to read the answer first | Look at what is running |
| 10 | `STOP` | It hunts with your friends' faces around it; the world falls apart; `kill` stops it for a while | Stop it |
| 11 | `DECIDE` | Help it (how much fear its first order asked for) or condemn it (its name). "1" is answered with what is meant | Choose before the bar empties |
| 12 | ending | First a card that tells the whole story in a few lines. Helped: it kneels in the square, the three it held step out in front of you, and they leave one by one at dawn. Condemned: it cannot find itself. The ending says there was another way | — |

## The fight does not come early

Reading a file, cutting a thread and `ps` each make it react. It comes down only after the player has read **its four
files** (what it is, its orders, its records, Noor's note), and then either typed `ps` or bothered it enough. After
`ps` it takes ten seconds.

## Kai's page

A player who dies a second time finds, in the inventory, a page from Kai: it goes to whoever is typing, so run first;
from the top of a tower it hardly reaches you.

## Never decided

If the countdown runs out while it is stopped, it wakes and keeps the player: the third ending.

## Coming back

A dead player can press R and return to life (not once the fight has begun). Nothing read is lost. Quitting and
returning keeps the step, the files and the fight.
