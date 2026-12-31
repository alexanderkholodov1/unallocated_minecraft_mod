# Appendix C — The contract

Status: agent draft for the owner's review. This build adds the contract to the technical base; it
does not yet implement the map or its scares. It requires no voice, no external services and no Fabric API.

## Editing the text in one place

The two JSON blocks below are the source of the contract texts: the first block is the Spanish text, the second is its
faithful English counterpart. Edit their values and run `python3 scripts/contract_text.py --write`. This updates only the
`contract.unallocated.*` keys: the Spanish block is written to every Spanish language file
(`es_es.json`, `es_ar.json`, `es_cl.json`, `es_ec.json`, `es_mx.json`, `es_uy.json`, `es_ve.json`) and the English block
to `en_us.json`. Both blocks must define exactly the same keys. The mod therefore works completely in both languages,
chosen from the game language (any Spanish locale shows Spanish; everything else falls back to English). CI runs
`python3 scripts/contract_text.py --check` and rejects any difference. There is no need to edit the copies by hand.

Spanish source (`contract-text:es`):

<!-- contract-text:es:start -->
```json
{
  "contract.unallocated.title": "UNALLOCATED · Acuerdo de entrada",
  "contract.unallocated.warnings": "Advertencias: luces intermitentes, sonidos fuertes, sustos, terror psicológico y sacudidas breves de la cámara.",
  "contract.unallocated.body": "Si continúas, aceptas que el juego use los datos que explica «Leer usos de datos». Todo queda en tu equipo.",
  "contract.unallocated.accept": "De acuerdo",
  "contract.unallocated.read": "Leer usos de datos",
  "contract.unallocated.uses.title": "Usos de datos",
  "contract.unallocated.uses.current": "Leemos lo que escribes en el chat del juego, tu nombre de jugador, dónde estás, hacia dónde miras y si corres. La historia reacciona a eso. También repite dentro del juego unos segundos de lo que hiciste; eso no se guarda.",
  "contract.unallocated.uses.local": "Al aceptar guardamos la fecha y la hora en unallocated/contract.properties, en tu equipo. La historia las muestra. Puedes borrar el archivo cuando quieras.",
  "contract.unallocated.uses.absent": "No usa micrófono ni cámara, no se conecta a internet ni a servicios de IA y no cambia tus opciones. El chat puede quedar en los registros normales de Minecraft.",
  "contract.unallocated.uses.future": "Si una versión posterior lee algo más, esta lista cambiará antes.",
  "contract.unallocated.uses.lore": "Reclaimer es un personaje de ficción. Fuera del juego, nadie mide tu miedo.",
  "contract.unallocated.previous": "Anterior",
  "contract.unallocated.next": "Siguiente",
  "contract.unallocated.back": "Volver al acuerdo",
  "contract.unallocated.leak": "Reclaimer: persona detectada · miedo 0/137 · esperando…"
}
```
<!-- contract-text:es:end -->

English source (`contract-text:en`):

<!-- contract-text:en:start -->
```json
{
  "contract.unallocated.title": "UNALLOCATED · Entry agreement",
  "contract.unallocated.warnings": "Warnings: flashing lights, loud sounds, jump scares, psychological horror and brief camera jolts.",
  "contract.unallocated.body": "If you continue, you accept that the game uses the data explained in \"Read data uses\". Everything stays on your computer.",
  "contract.unallocated.accept": "I agree",
  "contract.unallocated.read": "Read data uses",
  "contract.unallocated.uses.title": "Data uses",
  "contract.unallocated.uses.current": "We read what you type in the game chat, your player name, where you are, where you look and whether you run. The story reacts to it. It also plays back a few seconds of what you did inside the game; that is not saved.",
  "contract.unallocated.uses.local": "When you accept we save the date and time in unallocated/contract.properties on your computer. The story shows them. Delete the file whenever you like.",
  "contract.unallocated.uses.absent": "No microphone or camera, no internet or AI services, and your options are not changed. Chat may end up in Minecraft's normal logs.",
  "contract.unallocated.uses.future": "If a later version reads anything else, this list will change first.",
  "contract.unallocated.uses.lore": "Reclaimer is a fictional character. Outside the game, nobody measures your fear.",
  "contract.unallocated.previous": "Previous",
  "contract.unallocated.next": "Next",
  "contract.unallocated.back": "Back to the agreement",
  "contract.unallocated.leak": "Reclaimer: person detected · fear 0/137 · waiting…"
}
```
<!-- contract-text:en:end -->

## Proposed winks, for the owner to judge

- `body`: "Your response lets us begin. Thank you for cooperating." Slightly anxious administrative gratitude; it prepares
  the later "thank you for your data" without giving that reveal away.
- `uses.title`: "What we receive". The system speaks as an interested receiver.
- `uses.current`: "so the story can remember it". A literal promise: other modules may read the acceptance.
- `uses.lore`: "Your response is allocated. There is no need to repeat it. We will keep the first agreement with special
  care." It alludes to UNALLOCATED and to the persistence of the first agreement. It is administrative fiction, not an
  additional use.

The Reclaimer is not named and the fugitive model is not revealed. The screen stays still and silent, with no scares,
flicker or countdown. The warnings are on the first view, without opening the optional list. They warn about the content
planned for the experience; this package does not add those effects yet.

## Flow and local record

The first request for `TitleScreen` is replaced before it is initialized, through a client mixin on `Gui.setScreen`.
Fabric API is not needed in the player's installation. One button, **I agree** (**De acuerdo** in Spanish), accepts; there is no field to type in. It records `CLICKED`.
There is no questionnaire, checkbox, timer or mandatory reading. Escape returns from the optional list; on the agreement
it neither accepts nor opens the menu. To leave without accepting, close the game window. You can accept from any page of
the list. Now and then a broken line of the program's own shows under the agreement for a second: it is story, not a term.

The date and time of the receipt are read back once by the story, in the console of the world running on that computer.

Implementation note (validation of typed text): at the time of writing, `ContractSubmission.isAgreement` accepts only
"De acuerdo" (case-insensitive, trimmed), and `ContractReceiptLookup` and `EndingText` use the same literal. For the
English interface to accept "I agree", the check must accept both phrases (or the phrase of the active language).

Installation means the **game directory**, shared by its worlds and accounts. Changing world, account or JAR does not
repeat the agreement. A new directory does show it. The receipt is UTF-8 in
`<game directory>/unallocated/contract.properties`, with no data in worlds or in Minecraft's configuration:

```properties
schemaVersion=1
contractVersion=1
acceptedAt=2026-10-26T05:00:00Z
method=TYPED
typedText=De acuerdo
```

`Properties.store` may add a date comment and escape spaces/characters: it is read with `Properties.load(Reader)`.
`acceptedAt` is the local clock time expressed in UTC, not a server-verified time. The write goes to a temporary file
next to the target and replaces it atomically when the system allows. An incomplete, invalid or other-text-version
receipt shows the agreement again. The version stays at 1 for this draft; when new data uses are enabled, raising
`ContractStore.TEXT_VERSION` forces the revised list to be shown. A disk error is logged and lets that session continue
without another confirmation; persistence cannot be guaranteed if the directory is not writable.

To repeat it for video or tests: with Minecraft closed, delete **only** that file; or add
`-Dunallocated.contract.replay=true` to the profile's JVM arguments. This option shows it once on every launch and keeps
the first existing receipt. Remove the argument to return to normal behavior. Deleting the file removes the saved
acceptance; the next launch creates another when you accept.

`ContractClient.receipt()` exposes this session's receipt to future narrative callbacks. `ContractStore.read()` exposes
it to code that has the game directory. Both return `Optional`. `ContractSubmission` separates the input method from the
flow; a future voice integration can deliver another kind of method to `ContractClient.accept` without redoing the
screen. There is no microphone capture or permission in this package.

## Validation

CI compiles with Java 25 and runs the JUnit tests for reading/writing, inputs, replay and disk errors. The real-client
test uses the distribution JAR and takes screenshots of the contract, its uses and the title. The first launch verifies
that no title was initialized before accepting, that the list stores nothing and that accepting creates the receipt and
opens the title. Another process with the same directory checks that it skips the contract without rewriting the receipt.
In the first process it also tests going back to the screen and accepting with the button without rewriting the original
receipt; JUnit tests the replay option across sessions.

The client checks that the field has focus on appearing and on returning from the uses by button or Escape, without
clicking the field. It tests "no" + Enter → " dE AcUeRdO " + Enter, without Ctrl+A, and verifies the selection and the
text at each step. It also opens and closes the uses with real mouse events and accepts with a real click. Focus is set in
the `Screen.setInitialFocus()` hook, after the widgets are created; when returning with the mouse it is restored after
the click dispatch finishes, which could focus the already removed previous button. If a focus or text check fails, CI
saves a screenshot of the step before failing.

The mixin lives in `org.unallocated.client.mixin.contract`; the screen and its logic stay in
`org.unallocated.client.contract`. The JAR verifier (`scripts/mixin_packages.py`) walks all the configurations
registered in `fabric.mod.json`, including those brought in when other packages are merged, and requires every class
inside their packages and subpackages to carry the class annotation `@Mixin`. It also checks that the registered classes
exist. Its Python tests reproduce the startup failure caused by mixing logic with mixins, without loading those classes
or running Java.

Pending human review: legibility and focus at different GUI scales, keyboard, narrator, wording and tone of the winks,
home installation and video recording. The headless test does not decide whether the tone produces the intended emotion.

Technical references verified on 2026-10-26: [Gui mixin for 26.3](https://raw.githubusercontent.com/FabricMC/fabric-api/26.3/fabric-screen-api-v1/src/client/java/net/fabricmc/fabric/mixin/screen/GuiMixin.java),
[client test context](https://raw.githubusercontent.com/FabricMC/fabric-api/26.3/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/api/client/gametest/v1/context/ClientGameTestContext.java),
[test input with SDL](https://raw.githubusercontent.com/FabricMC/fabric-api/26.3/fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/impl/client/gametest/TestInputImpl.java).
