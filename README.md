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

## 0.3.0 — Reactor conversion and interface

Attach one access panel (two pixels thick) to an external side of a regular Create fluid tank.
The entire connected tank becomes windowless, retaining Create’s original tank color, and all its faces (including every constituent
block) expose item and fluid ports. The native tank is the reactant fluid reservoir; its independent
product reservoir is the same capacity. Automation fills only the input tank with compatible fluid
and drains only output fluid. Items enter only the reactant inventory and are extracted only from
the product inventory. The panel remains an additional automation port.

Right-click the panel to open the reactor GUI. The two item inventories are directly editable and paged:
use the arrow buttons to access more slots. Select a reaction with the recipe button. Pick up a standard
filled or empty bucket on the cursor and click either fluid gauge to fill or drain exactly 1000 mB.
Cleaning reagent uses a native NeoForge/Minecraft fluid bucket model and standard BucketItem behavior.
The existing bucket registry ID is retained for compatibility with saved worlds.

- 1 Nether quartz + 1 redstone dust + 250 mB water → 250 mB cleaning reagent, 100 ticks per reaction at volume 1.
- 4 technical silicon + 250 mB cleaning reagent → 3 polycrystalline silicon, 160 ticks at volume 1.
  Requires active boiler heat beneath the tank (e.g. fueled blaze burner).
- Smelt polycrystalline silicon into a low-grade monocrystalline ingot (200 ticks furnace / 100 ticks blast furnace).

Volume is the number of blocks in the merged Create tank. Each block contributes two input item slots,
one output slot, native tank capacity for reactant and the same fluid capacity for product; work advances
by the volume each tick. A tank cannot operate as a reactor and a steam boiler simultaneously.
If tanks merge, only one panel operates; other panels retain their contents.

The two chemical reactions are also listed in a dedicated JEI category (JEI is optional).
Run the server-side reactor regression tests (production, all-sided ports, GUI buckets, conversion and removal) using `./gradlew runGameTestServer` with Create in `run/mods/`.

## 0.4.0 — Czochralski crystal puller

Build the supplied 3×3×5 structure upright, in any horizontal orientation:
nine blaze burners, nine industrial iron blocks, iron around a central fluid tank,
the core and two opposing horizontal gearboxes with the access panel on a perpendicular side
and industrial iron filling the other positions, then nine industrial iron blocks on top.
Connect a kinetic network to a gearbox. The core imposes 32 SU per RPM.
At least six of the nine burners must be superheated (SEETHING).
The panel opens only for a complete structure. It holds 16 polycrystalline silicon,
one low-grade monocrystalline ingot and one output ingot. The process takes 60 seconds
at 64 RPM (linear scaling); loss of heat or rotation pauses it. Breaking any structural
block invalidates the GUI and drops its inventories at the broken position.
The core and access panel have crafting recipes and JEI displays the crystal-growing recipe,
operating conditions. All MicroFab items are in the dedicated creative tab.

## 0.4.1 — JEI cleanup

Removed Czochralski assembly information and chemical reactor text explanations from JEI. Processing recipes are unchanged.

## 0.5.0 — Silicon wafers

Cut one monocrystalline ingot on a Create mechanical saw into 16 raw silicon wafers.
A chemical reactor converts one raw wafer plus 250 mB of cleaning reagent into one
cleaned wafer (120 ticks at volume 1, no heat needed). Bulk washing with water then
converts the cleaned wafer into one finished silicon wafer. All three recipes are
shown in JEI, and all wafers are in the MicroFab creative tab.

## 0.5.1 — Visual polish

Flat industrial-style reactor panel item, untinted windowless reactor tanks, and animated 3D equipment previews for the reactor and Czochralski JEI categories.

## 0.5.2 — White wire prototype

One white-grey surface-mounted analogue redstone wire, placed on solid faces.
Connected wires carry the strongest external signal (0–15) without attenuation;
on removal of the source or a wire, the network recalculates its signal. Standard
vanilla redstone input/output and dust interoperability. Craft four wires from
a copper ingot and redstone dust. No external wiring mod dependencies.

## 0.5.3 — Wire corner geometry

Connected wires wrap around exterior block edges with a single 2×2×3 pixel corner segment.
Wire is grey when unpowered and lighter grey when carrying any nonzero signal.

## 0.5.4 — Wire texture atlas

Wire atlas files `white_wire_off.png` and `white_wire_on.png` are 16×16.
Top: x=0–15, y=0–2; side: x=0–15, y=3–4; end: x=0–2, y=5–6;
junction: x=4–6, y=5–7. Arms and exterior bends use cropped 1:1 UVs;
the item uses the off atlas. Any nonzero signal selects the on atlas.

## 0.5.5 — Continuous straight wire UVs

Straight and terminal wire pads use the longitudinal strip instead of the
junction texture, preserving the stripe across each block.

## 0.5.6 — Colored insulated wires

16 vanilla dye colors; matching colors connect without attenuation and different
colors do not link, including on corners or shared supports. Vanilla dust can
bridge colors deliberately. Dye a white wire to craft a colored wire. All wire
ends show one red pixel at the bottom center of the 3×2 cross-section.
Existing saved wires remain white.

## 0.5.7 — Saturated powered wires

Powered colored wires increase brightness without mixing in white.

## 0.6.0 — Bundled buses

17 surface-mounted buses (16 jacket colors and universal), each with 16
independent analogue channels. Wires tap their own color; bundled buses
connect to matching jackets or universal buses, without attenuation. Buses
do not interact directly with vanilla redstone. Universal bus: four white
wires and paper; dye a universal bus to choose its jacket. Dimensions:
6×4 pixels, muted gray body, central color stripe and no red end contact.
Wire junction sides no longer display end contacts.

## 0.6.1 — Bus markings follow connections

Bus junction markings show only connected directions, not an unconditional cross.

## 0.6.2 — Neutral universal bus

Universal bus top is solid gray with no stripe; occupied channels lighten it.

## 0.6.3 — Inner corner geometry

Perpendicular connected arms meet without overlapping volumes or duplicate junction faces.

## 0.7.0 — Digital logic gates

AND, NAND, OR, NOR, XOR, XNOR, their three-input variants, NOT and BUF.
Half-block smooth-stone plates with directional schematic symbols. Left/right
inputs, a rear input on three-input gates, and rear-only inputs for NOT/BUF.
Front output is 0 or 15; any nonzero input is logical one. Two game ticks
of propagation delay. Recipes, loot and creative entries for all gates.

## 0.7.1 — One-tick logic

Gates sample settled inputs together and publish their results exactly one game
tick later (50 ms at 20 TPS). Wires and all bus channels settle together in that
tick; distance, wire/bus transitions and direct gate connections add no extra ticks.

## 0.7.2 — Gate symbols

Precisely centered, symmetric 64×64 schematic artwork with consistent strokes and aligned ports.

## 0.7.3 — Gate item icons

Centered top-down gate icons with consistent margins in the inventory and JEI.

## 0.7.4 — Gate placement direction

Newly placed gates face away from the placing player.

## 0.8.0 — D flip-flop

DFF plate: Q on the front, D at the rear, CLK on the left. Samples the
settled D input on each rising CLK edge and publishes the captured bit one
game tick later, even if D or CLK has since changed. Q and clock/capture
state persist across saves. No new combinational gate delays.

## 0.8.1 — Additional flip-flops

TFF, DFF-R, and two-block DFF-RS. Asynchronous active-high reset/set, reset priority, one game tick output latency.

## 0.8.2 — Gate connectivity and item model

Fixed DFF-RS inventory UVs and restricted logic slab terminals to floor-mounted wires.

## 0.9.0 — Circuit platform

Platform blocks form a continuous outlined area, allow one block per world column and keep their chunks ticking using persistent NeoForge tickets.

## 0.9.1 — Bus appearance

Bus textures no longer change with channel power.

## 0.9.2 — Configurable I/O ports

One port per block, oriented external face; IN/OUT, scalar or selected bus channel. A connected platform side allows one scalar port or multiple bus ports. Color duplicates are reserved for future compile-time validation.

## 0.9.3 — I/O block appearance

Full polished-andesite I/O blocks with centered IN/OUT labels and directional arrows.

## 0.10.0 — SystemVerilog generator

Compiles a connected platform footprint above its surface into a flat module main. Each cable channel is a net; multiple drivers are ORed. Checks I/O conflicts, incomplete DFF-RS, unsupported redstone and combinational cycles. Source sheets store only HDL and a custom name in item components.

## 0.10.1 — Direct-contact wiring and bare wire

Wires no longer transmit through passive support blocks. Bare wire is a 2-by-1 uncolored conductor joining insulated wire colors but not directly tapping buses.

## 0.10.2 — Client-side SV export

Right-click a SystemVerilog sheet to read its source and export UTF-8 HDL to the local game directory under microfab/exports. Existing files are never overwritten; Copy Code is a disabled placeholder.

## 0.10.3 — SystemVerilog import

In the generator, enter a UTF-8 filename (with or without .sv) from the client's microfab/imports folder and select Import. The server verifies the source before issuing a sheet. The supported subset is one ANSI module main with scalar side/channel ports, declarations, continuous assignments, complete always_comb and positive-edge always_ff with optional priority asynchronous controls, bounded fixed vectors and expressions. Other constructs, multiple drivers, undriven signals, latches and combinational feedback are rejected. This is intentionally not a general SystemVerilog compiler.

## 0.10.4 — Source viewer polish

Removed the Copy Code placeholder. Export no longer retains mouse focus after activation.

## 0.10.5 — Bulk wiring removal

Support-loss checks are deferred by one game tick, so same-tick bulk block replacement can remove wiring without spawning item drops. Wires left without support still drop normally.

## 0.11.0 — Creative fabrication and selectors

Use an SV sheet on the creative fabricator with a silicon wafer in the inventory. It consumes one wafer, preserves the blueprint, and gives a source-bearing chip. The first fabrication engine accepts scalar Boolean logic, complete combinational assignments and positive-edge flip-flops with optional priority asynchronous controls. A placement has independent register state. Its ports rotate with the block and connect to floor-mounted scalar wires or bus channels. Generated designs can include chips and use content-addressed child modules. The MUX and DEMUX select one of sixteen bus channels using dye channels 0 through 3 as the address, least significant bit first.

The Czochralski core renders its rotating shafts directly. Burners are heat sources, not structural blocks; dropping below six superheated burners resets growth progress without dismantling the machine.

## 0.11.1 — Whole-bus I/O and configurable selectors
- Whole-bus ports pass all 16 channels bidirectionally with no loss; SV export infers each pin direction from internal drivers.
- Scalar wires attach to the internal face of the I/O block only.
- MUX/DEMUX support 1–4 address bits (2–16 channels), configurable in their GUI.

## 0.11.2 — Whole-bus terminal fix
- Full-bus I/O accepts a bus only on its inward face and no longer bridges to the exterior. SV pin inference is unchanged.
