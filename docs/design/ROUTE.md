# The route: what the player sees, does and can get wrong

Written 2026-12-24 after the owner's verdict on 0.6.0: "no se entiende, esta lleno de bugs y FULL soft locks, el 100% se pierden y no llegan a
NINGUN final". Where this file and an older design document differ, this file prevails. His words: `docs/intent/`.

## Rules
1. **A timer only adds guidance. The story advances through something the player did.** No timed death, no timed chapter change.
2. **One objective is always on screen** and stays until it is met. An action bar line is flavour, never the only instruction.
3. **What the player has found stays on screen** (the contract's number, the process number, its name).
4. **Every step can be repeated and has a way out** after dying, falling, leaving, closing the game or typing nonsense.
5. **Help grows in three steps:** the goal; where or how; the exact action.
6. **Progress belongs to the group; death, depth and attention belong to each player.**

## Steps
| # | Place | Objective on screen | What the player does | If it goes wrong |
| --- | --- | --- | --- | --- |
| 1 | Hub | Follow the road to Noor's house | walks; the road, lamps and signs lead there | straying: the objective shows direction and distance |
| 2 | Noor's house | Read Noor's diary | opens the diary | the diary cannot be lost: it goes back to the lectern |
| 3 | Mine | Go down into Noor's mine | walks down a natural cave | same direction and distance |
| 4 | Repeating stretch | none new: the player must notice | turns back once they notice | third pass: "I have been here"; fifth: the objective says to turn back; it opens either way |
| 5 | The fall | none | the floor breaks behind the turn; falls down a real shaft | the landing never hurts |
| 6 | Corrupted copy of the mine | Get out of the mine | walks out by the way they know, into the corrupted world | falling into the void returns them to the last ground |
| 7 | Its village | Find out who is here | approaches the fallen souls; the first death happens there | standing still changes nothing: the objective stays |
| 8 | Death screen | the screen itself | "Not yet" (stay) or "I agree" (return) | both continue the story |
| 8b | Alive again | Sleep in Noor's bed to go back | sleeps, or goes down the mine again | either one works, as often as needed |
| 9 | Dead, depth 1 | Use the chat: it is its console now | `help`, then the two files that do not agree (1.37 and 0.82) | wrong commands answer with what would work |
| 10 | Dead, depth 2 | Find out why it never ends | the log and Noor's second note | same |
| 11 | Dead, depth 3 | Find its process number | `ps` | same |
| 12 | The fight | Stop it: `kill` and its number | runs, climbs, types | falls and captures return them to the fight; each failure gives more time |
| 13 | It is stopped | Decide how it ends | gives it the contract's number, or writes its name in its own list | waking up again is not a loss: stop it again |
| 14 | Ending | none | COMPLETE, POISON or CONSUMED, with the whole story told | the group ends together |

CONSUMED is reached only by letting the visible countdown run out, announced beforehand.

## Places
- Dry land with its own relief. Buildings and roads follow the ground; the ground is never levelled in rectangles.
- The world outside the built area is generated from the same seed, so it has no edge.
- The corrupted world is a copy of the same place. The change of dimension hides inside the fall, in the dark.

## Accepted when
A person who only reads the screen reaches an ending. The same holds for a player who stands still and then continues, leaves the road, dies at
every step, types nonsense, falls into the void, closes and returns at every step, and for two players together.
