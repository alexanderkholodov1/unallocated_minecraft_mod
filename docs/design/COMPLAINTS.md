# Every complaint, and where it stands

**2026-12-29:** his run of the whole game reopened the story, clue, server and death-menu rows. The story was rebuilt
the same day from the page he approved ([LORE.md](LORE.md), [ROUTE.md](ROUTE.md)); where a row below describes the older
build, the next table is what holds.

| Now | Status |
| --- | --- |
| No goal on screen until the player is lost; then goal, place, command | Built; the builder's tests only |
| The server is four friends' (no sidebar, no crowd); each house holds one thing about its owner | Seen in pictures |
| The death menu is the game's own, plus one button that looks like a fault | Seen in pictures |
| One required death; then four numbered files tell what it is, its orders, its records and Noor's note | Seen in pictures, Spanish, at his screen's layout |
| The number to type is asked as an amount of fear, not as "the number of its first order" | Seen |
| The helped ending happens in front of the player, with the three it held | Seen in pictures |
| A world made for an earlier story is not offered to continue | Tested with a copy of his world |


Sources: the owner's playtests and chats of 2026-11-01 (T1 = 0.3.0, T2 = 0.4.0; T3, T4 and messages M1–M20), in the private knowledge base (`caspian-kb/projects/unallocated/`).

**Solved** = built and seen working in the running game. **Built** = in the code, not yet seen in the running game. **Pending** = not done.
"Solved" is the builder's check, never his approval.

## Getting lost, soft locks, endings
| Complaint | Status | Where |
| --- | --- | --- |
| Nobody understands it, everybody gets lost, nobody reaches an ending (0.6.0) | Built; needs his walk and people who do not know it | one objective always on screen, `route/Step`, `client/route/RouteClient` |
| Soft locks: trapped by blocks, holes, red plants (T1) | Solved | the map is walked by a program while it is built: no pit, no jump on the way (`map/Walk`) |
| The story moves by timers; monster appears and gets stuck (T1, T2) | Solved | every step comes from something the player did; nothing chases before the fight |
| Dying without explanation (T1) | Solved | each death has a cause on screen: the double, the bed, the mine, the console |
| "I agree" must bring you back to normal life at the spawn; the corrupted world is only for the dead (T1, T2, T3) | Solved | `Route.respawn`, `Route.revive` |
| "Not yet" must continue where you fell, no second welcome kit (T2) | Solved | the choice and the return are one step on the server |
| Does not know how to reach the next trial (T3); sleeping must kill you after the first (T4) | Solved | the objective names both ways: a bed or the mine. The arrow leads to an open bed in the plaza, in view from where they wake up; lying down closes the eyes |
| Falling in the fight ended the game (T3) | Solved | a fall returns to the square |
| No way to reach the other endings (T2) | Solved | COMPLETE, POISON and CONSUMED reached in the game |
| The end looked like an error (T2, T3) | Solved | the ending is played in the world, then typed on black |

## Map
| Complaint | Status | Where |
| --- | --- | --- |
| Cut sea, water wall, terraces, too perfect (T2, T3, 0.6.0) | Solved | new place on dry natural land; the world goes on past the town |
| Spawn does not look like a server; "hundreds of players" does not match (T1, T2) | Built; his eye decides | square, streets of claims, shops, arena, farms |
| Signs with the number of players (T1) | Solved | none; the count is in the sidebar and the server list |
| Mine: artificial, too short, ends in a teleport (T1–T4) | Solved | long natural cave, a stretch that repeats without a seam, a floor that breaks when they recognise the candles and go up to them or turn back; one repetition is enough to be told; glowing lichen marks the dark part of the descent |
| You must fall into the copy and come out at the same place, rotten (T2, T3) | Solved | the change of world hides inside the fall |
| The corrupted world was patches of blocks changing before your eyes with their sound (T1) | Solved | a whole separate copy, built beforehand |
| Purple room as "kernel" (T1, T2) | Solved | removed; the console is the chat |
| Which hill? The figure through the spyglass is never found (T1, T3) | Solved | it stands at Noor's door, at the end of the road, in the middle of the view, and waits there until it is looked at; the line says where (`SpyglassBait.stands`) |

## Story and clues
| Complaint | Status | Where |
| --- | --- | --- |
| Introduction before entering, a hint that it is horror, no verbosity (T1, T2) | Solved | black screen, then the server list |
| Entering must feel like a real server: title, player list, menu items (T1) | Solved | title, Tab list, sidebar, server selector |
| Night falls without reason (T1) | Solved | it falls when you read the diary |
| Diary: "day 1", list of features, colons (T2) | Solved | rewritten |
| Comments that nobody would say (T2) | Solved | rewritten |
| "Stay as a Puppet" tells the lore (T2) | Solved | "Not yet" |
| Commands must be discovered, alive and dead; explain them (T3, M2, M3) | Solved | contract, configuration, log, Noor's and Zuri's notes; the game shows each one before asking for it |
| COMMAND NOT AVAILABLE / PERMISSION DENIED with an explanation (T4) | Solved | `route/Console` |
| Too many attempts, no clear next file (T4) | Solved | the objective asks for the first thing still missing |
| Same book given as new; Noor's notes missing in the second run; a third author (T4, M16) | Solved | Noor I, Noor II, then Zuri |
| Kai's message at the start (T3) | Solved | removed |
| The last lines must be signed by the Reclaimer (M14) | Solved | `<Reclaimer>` |
| Explain the whole story at the end (M3) | Solved | four typed pages per ending |
| Playing again shows nothing (T2) | Solved | first card, player list and welcome line |

## The other side
| Complaint | Status | Where |
| --- | --- | --- |
| Threads look like blocks, only in one place, no sound; must rise to the sky (T1–T3, Tour 2) | Solved | own model, everywhere, sound when crossed |
| Cutting threads makes no sense (T1, T2) | Solved | a cut warns it, and it takes you deeper |
| People standing still; where are the hundreds? (T2, T3) | Solved | fourteen souls with skins of others, each repeating its own movement |
| The Reclaimer seen before the climax (T1, T2, M2) | Solved | at most a face for less than a second |
| Heap screamer too close to read (Tour 1) | Solved | that scene no longer exists; the first death is the double, seen from ahead |
| Objective or hint over the chat (Tour 4) | Solved | panel at the top left, and the chat, open or closed, ends under it and under any title or remark (`ChatRoom`) |

## The fight
| Complaint | Status | Where |
| --- | --- | --- |
| Must be much bigger and come from the sky when you type (T2, M9) | Solved | giant, lands when `ps` or `kill` is typed |
| Must feel like a boss fight (M6, M7) | Solved | it charges when it lands, `kill` does nothing while it is close, it wakes up again and has to be stopped more than once; lashes marked on the ground, souls in the way, console shut mid-line |
| Places to climb (M7) | Solved | two towers, their doors facing the square; it stops under them and `kill` works from the top |
| World falling apart, red sky (M7, T3) | Solved | |
| Visible countdown with enough time (T3, M3) | Solved | 150 s after a 20 s notice, longer after each capture, paused while it is awake; the bar gives first the time to type before it wakes again (`HoldClock`) |
| Kill stops it for too long (T4) | Solved | wakes up after 50 s the first time and 40 s from then on, and the bar says when; stop it again |
| Once stopped, the final commands and what they do must be clear (M7) | Solved | on screen while it is stopped |
| Starts indoors, hides the giant (Tour 3) | Solved | the square, outdoors |

## Sound and small things
| Complaint | Status | Where |
| --- | --- | --- |
| Vanilla music (T2) | Solved | silenced in a session |
| Ugly silence; tension while typing (T1–T4) | Built; needs ears | ambience on both sides, each command raises it |
| Repeated "beeps" (T1) | Built; needs ears | sounds belong to places and acts |
| Victory sounds and music (T4) | Solved | COMPLETE |
| Lagged death menu, "I agree" slips away (T2) | Solved | |
| Texts that vanish before they are read (T2) | Built | the objective stays; lines remain in the chat |
| Pause menu taken over, rarely (T2) | Solved | once per game at most, 3 in 10 pauses; seen with the chance forced |
| The map must be inside the JAR (M10) | Solved | |

## What is still wrong or unknown
- Nobody has played the rebuilt story from start to end. The automated walks teleport between places; only the builder
  has seen it, and he knows the answers. His acceptance rule (a tester ends knowing the whole story) is untested.
- Sound was only checked as "it plays"; nobody has listened to it.
- Under the test harness only, the client often dies on Hearth (0xC0000005, no Java report), at the title screen or
  just after joining the world, or freezes in the harness's own threads. It did not happen in his recorded run through
  the play tool. Cause unknown. `scripts/local_play.py` starts that game again, says so and keeps the log.
- The lag he saw in play is unexplained: the arrow maps take about 3.5 s, but only while the world loads.
- The README still describes 0.5.0; rewrite its player sections before a release.
- The dedicated server and other Fabric API versions have not been tried with this build (CI, on demand).
