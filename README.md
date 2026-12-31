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

For development runs, place a compatible Create JAR and its required dependencies in `run/mods/` before calling `./gradlew runClient` or `./gradlew runServer`. MicroFab uses the Create tank and heater APIs; Create and JEI API dependencies are compile-only. JEI is optional.

Translations live in `src/main/resources/assets/microfab/lang/`. To add a language, copy `en_us.json` to the corresponding Minecraft locale filename and translate its values, keeping the keys unchanged.

## License

GNU Affero General Public License v3.0; see [LICENSE](LICENSE).

## 0.2.0 — Chemical reactor

Attach one access panel (two pixels thick) to an external side of a regular Create fluid tank.
The tank's existing fluid inventory is the reactant tank. Pipes may feed it directly, or through the panel.
The panel exposes item input/output on every exposed face; funnels and chutes can insert ingredients and
extract only finished products. The separate output-fluid tank can be drained through the panel.
Right-click the panel with an empty hand to cycle reactions. Sneak-right-click to collect one stack
(products first), or inspect its status. Right-click with an ingredient or fluid container to insert it
manually. Empty the input tank via its normal pipe connections if changing to an incompatible fluid.

- 1 Nether quartz + 1 redstone dust + 250 mB water → 250 mB cleaning reagent, 100 ticks per reaction at volume 1.
- 4 technical silicon + 250 mB cleaning reagent → 3 polycrystalline silicon, 160 ticks at volume 1.
  Requires active boiler heat beneath the tank (e.g. fueled blaze burner).
- Smelt polycrystalline silicon into a low-grade monocrystalline ingot (200 ticks furnace / 100 ticks blast furnace).

Volume is the number of blocks in the merged Create tank. Each block contributes two input item slots,
one output slot, native tank capacity for reactant and the same fluid capacity for product; work advances
by the volume each tick. A tank cannot operate as a reactor and a steam boiler simultaneously.
If tanks merge, only one panel operates; other panels retain their contents.

The two chemical reactions are also listed in a dedicated JEI category (JEI is optional).
Run the server-side reactor regression tests using `./gradlew runGameTestServer` with Create in `run/mods/`.
