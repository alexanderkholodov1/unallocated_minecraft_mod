# The route: what the player sees, does and can get wrong

This is how the game should be, not a description of the build. Written 2026-12-24 after the owner's verdict on 0.6.0: "no se entiende, esta lleno de bugs y FULL soft locks, el 100% se pierden y no llegan a
NINGUN final". Corrected 2026-12-25 with the changes he approved that day. Where this file and an older design document differ, this file
prevails. His words: `caspian-kb/projects/unallocated/`. One player first; several players together come after this story is finished.

## Rules
1. **A timer only adds guidance. The story advances through something the player did.** No timed death, no timed chapter change. The only
   countdown that can end the game is the one in step 13: always visible, with time to spare. A number on screen is
   always the time the player really has.
2. **One objective is always on screen** and stays until it is met, with direction and distance when it is a place. An action bar line is
   flavour, never the only instruction.
3. **What the player has found stays on screen** (the contract's number, the process number, its name).
4. **Every step can be repeated and has a way out** after dying, falling, leaving, closing the game or typing nonsense.
5. **Help grows in three steps:** the goal; where or how; the exact action, with the key to press.
6. **Progress belongs to the group; death, depth and attention belong to each player.**
7. **The player never needs to know a command beforehand.** The game shows it on screen before it asks for it. With or without `/`, in capitals
   or with small mistakes, it is understood.

## Steps
| # | Place | Objective on screen | What the player does | If it goes wrong |
| --- | --- | --- | --- | --- |
| 0 | Black screen, then the server list | none | reads who they are and why they join; presses "Join server" | Esc skips the text |
| 1 | Hub | Follow the lantern road to Noor's house | walks; from the spawn the road runs straight through the arch to her lit door; someone stands at that door until looked at with the spyglass, then closer each time | straying: direction and distance |
| 2 | Noor's house | Go into Noor's house and read her diary | opens the diary on the lectern: the living world's clues (the mine, the chat after death) | walking round the house keeps this objective; the diary stays on the lectern, a copy goes to the inventory |
| 3 | Mine | Go down into Noor's mine | leaves by the back door, up the lit steps, and walks down a long natural cave | same direction and distance |
| 4 | Repeating stretch | Reach the end of the mine; the second time the candles come into sight: Look at the candles; past them: This mine has no end, turn around | walks on; sees the same candles again, now with a blue fire over them and a whisper from them; goes up to them, touches them or turns back | turning back before anything has repeated: the mine answers and the objective says to go on; whoever walks past the candles is told to turn round before the third time; it opens either way, a little after that |
| 5 | The fall | none | the floor breaks under them after the turn; they fall down a real shaft, in the dark | the landing never hurts |
| 6 | Corrupted copy of the mine | Get out of the mine | walks out by the way they know, into the corrupted world | falling into the void returns them to the last ground |
| 7 | Its village | Find out who is here | the fallen souls repeat recorded movements; one stands still, turned away, wearing the player's own skin. **Approaching it is the first death:** it turns, and the face is not theirs (a scare, never a chase) | standing still changes nothing: the objective stays |
| 8 | Death screen | the screen itself: it lags, "I agree" slips away | "Not yet" (stay dead, where they fell) or "I agree" (alive again, at the hub) | both continue the story |
| 8b | Alive again, night | Sleep in a bed to go back | sleeps in the open bed of the plaza, in view from where they wake up, or in any other (the eyes close, a scare and death), or goes down the mine again; a new note waits in the inventory each time, the third time from Zuri | either one works, as often as needed |
| 9 | Dead, depth 1 | Use the chat: it is its console now | `help`, then the two files that do not agree (1.37 and 0.82). **Reading both is what it hears:** once there was time to read them, or the player walks away, it comes and takes them deeper | wrong commands answer with what would work |
| 10 | Dead, depth 2 | Find out why it never ends | the log and Noor's second note: its name, and that it cannot finish. It hears that too | same |
| 11 | Dead, depth 3 | Find its process number | `ps`. **Typing `ps` or `kill` is what brings it down from the sky**; it is the first time it is seen | `kill` before it lands answers that it is not here yet |
| 12 | The fight | Stop it: `kill` and its number | runs, climbs, types; it wakes up again, after long enough to read and type an ending, and has to be stopped again | falls and captures return them to the fight, and each one makes it slower to come back |
| 13 | It is stopped | Decide how it ends | gives it the contract's number, or writes its name in its own list, before the countdown ends. The bar empties when it wakes next, and its text says that moment first and then when it wakes for good; in the last stretch both are the same | waking up again is not a loss: stop it again; each capture adds time to the countdown, and the bar shows it |
| 14 | Ending | none | COMPLETE, POISON or CONSUMED, each with its animation and the whole story told | — |

CONSUMED is reached only by letting the visible countdown of step 13 run out. The objective says so while it runs.

**Going deeper.** Depth is the number of deaths, up to three. A dead player can always go deeper by cutting one of its threads: the cut warns it
and it comes. A living player can always go back by sleeping or by the mine. So no choice on the death screen, and no order of reading, closes the
way. What was not read at one depth can still be read at the next; the objective asks for the first thing still missing.

## What belongs to each part
- **The console.** It is the console of the kernel of the server that runs the Minecraft server, and the chat of a dead player reaches it. The
  kernel is not a place: there is no room. The commands are discovered, after dying several times: the living world hides what to type, each
  death gives more notes, and the console refuses with an explanation what the player cannot do yet.
- **Threads.** Everywhere in the corrupted world, rising into the sky. Seen only when dead. Crossing one makes it sound up to the sky; cutting
  one alerts the Reclaimer. Sneaking through one is silent.
- **The Reclaimer.** Huge. Comes down from the sky. Never walks the world before step 11. Until then: a face for less than a second, sounds from above.
- **Fallen souls.** Skins of other players, degraded. Each repeats its own recorded movement (walking a round, digging, building, dancing,
  looking for a door that is not there). They never kill. In the fight they get in the way; when it is stopped they freeze.
- **Clues.** Some alive, in the normal world (the diary, the signs of the claims, the notes that appear after each death); the rest in the console.
- **Fight.** Outdoors, red sky, the world falling into the void, towers and roofs to climb where it takes long to arrive. A walkable core and the
  towers never disappear. Falling returns to the fight.
- **Sound.** No vanilla music and no dead silence. Tension grows with each command typed. Music of victory in COMPLETE.
- **Rare touches.** The pause menu is taken over at most once. When someone plays again, the server knows they were here.

## Places
- **It looks like a real public server:** its name as a title on entering, 0 players online because it is abandoned, a player list on Tab, items that open menus, claims with owners.
- **The mine is a long natural cave,** never a dug corridor. One stretch of it repeats without the player feeling it, and once broken it does not
  repeat again. The next light is always in sight, and nothing on the way can hold the player.
- Dry land with its own relief. Buildings and roads follow the ground; the ground is never levelled in rectangles.
- The size matches the story: a public server of hundreds of players, with a spawn, streets of claims, shops, an arena and farms.
- The world outside the built area is generated from the same seed, so it has no edge.
- The corrupted world is a copy of the same place that breaks up into the void with distance. The change of dimension hides inside the fall, in
  the dark: no loading screen, same speed, same look.

- **The first walk needs no arrow.** Spawn, arch, lantern road and Noor's door are on one straight line with nothing in the way; behind her house
  the same lanterns go on to the mine. That road is the only one lit and the only one with pale paving; no other street may look like it.
  Her house has the only green roof and the only smoking chimney.
- **Nobody gets stuck beside the road.** No bank two blocks high within reach of it, no pit. Building the map fails if one appears, if her door
  or the next lantern is out of sight from the road, or if the arrow fails from any spot near it, in either world.

## What a direction may do
- An objective never changes back because the player walked round something, and its arrow never swings from one side to the other.
- Every objective that has a place shows an arrow and a distance. An item never points anywhere by itself.
- The arrow is flat, so when the way goes straight up or down the panel says "above you" or "below you" with the metres, and on the goal itself
  "right here", never "0 m". Close to something to use, the objective says what to look at and which key.
- An arrow never leads on where there is nothing to reach. While the mine repeats it points to the candles, and then back.
- A player sent to a thing that exists many times is led to one that needs no search: in the open, on the ground, without a door on the way.
- What the player has just done must look done. Lying down shows the dark, never a chat or a button to get up again.
- Nothing covers the lines a player has to read or type. The objective, the titles, the remarks and the captions of sounds each have their own
  place, and the chat ends where they begin, open or closed: it shows fewer lines, and the older ones are reached by scrolling.
- What the console answers stays long enough for a slow reader, and what comes because the player read something waits until it could be read.
  Whoever walks away has finished reading.

## Accepted when
A person who only reads the screen reaches an ending. The same holds for a player who stands still and then continues, leaves the road, dies at
every step, types nonsense, falls into the void, and closes and returns at every step.
