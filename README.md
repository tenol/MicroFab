# MicroFab

A NeoForge 1.21.1 mod for silicon manufacturing and digital logic.

## 0.1.1

- Quartz powder, coal powder and technical silicon in the Ingredients creative tab.
- Crushing: 1 Nether quartz → 2 quartz powder; 1 coal → 2 coal powder.
- Superheated mixing: 2 quartz powder + 1 coal powder → 1 technical silicon.
- Native Create processing recipes are exposed through Create’s JEI integration when JEI is installed.
- The former `microfab:silicon` item has been removed.
- English and Russian translations.
- Requires Java 21, NeoForge 21.1.209 or newer in the 21.1 series, and Create 6.x for NeoForge 1.21.1 (including its required dependencies).
- Use the same mod JAR on both client and dedicated server.

## Build

Run `./gradlew build` (Windows: `gradlew.bat build`). The JAR is in `build/libs/`.

For development runs, place a compatible Create JAR and its required dependencies in `run/mods/` before calling `./gradlew runClient` or `./gradlew runServer`. Create is currently declared as a required runtime mod; no Create API calls are used yet.

Translations live in `src/main/resources/assets/microfab/lang/`. To add a language, copy `en_us.json` to the corresponding Minecraft locale filename and translate its values, keeping the keys unchanged.

## License

GNU Affero General Public License v3.0; see [LICENSE](LICENSE).
