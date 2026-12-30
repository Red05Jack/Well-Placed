# Well Placed

*[Deutsch weiter unten](#deutsch)*

A Fabric mod for Minecraft 26.4.1. Small blocks share one block space, everything sits on slabs and stairs without a gap, and every slab can
stand upright. It works with the blocks of the game and of all other mods, and it contains no textures of its own.

The server and every player need the mod. It requires Fabric API. Mod Menu is optional.

## Functions

**Small blocks**
- Up to four small blocks (candles, pots, flowers, lanterns, buttons, torches ...) share one side of a block. The shape of a block decides whether
  it is small, so this also works for other mods.
- Levers, wall torches, fences, walls, panes, bars, and gates need two of the four places.
- They are arranged naturally, like sea pickles, with at least one pixel between them if there is enough space. The point you click decides the
  direction. Two levers always stand side by side, and on a step or half of a side they lie lengthwise.
- Every block keeps its own hitbox and its own behavior: light, redstone, growing, oxidizing, drops.
- Blocks on top of a small block stand exactly above it, also on slabs and stairs: chains, end rods, lanterns, fences, and full blocks.

**Fences, walls, panes, bars, and gates**
- Two rows fit into one block space, never more. They have fixed places in the middle of each half. Only corners where both rows run around side
  by side use diagonal places.
- A fence always counts as the main block, no matter what was there first. Shaders therefore treat it as a fence, not as the flower next to it.
- A fence moves aside when a small block is placed next to it. Corners of panes and fences stay clean, no matter what was there first.

**Slabs and stairs**
- Blocks sit on slabs and on both steps of stairs without a gap. Full blocks and slabs can be stacked on slabs.
- A block goes where you aim: only a click on the slab lowers it. A block placed against a wall or ceiling keeps the normal height, and one placed
  against a lowered block takes over its height. Blocks that need a floor, such as rails and carpets, always sit on the slab.
- Rails, minecarts, item frames, paintings, snow, arrows, and leashes use the real height. Pistons move the height and all small blocks along.
- A water bucket on an upper slab pours the water on top of it. While sneaking, the water goes into the slab.
- Redstone dust connects over half steps in both directions. Upper slabs only lead up, as in the normal game.
  On an upright slab, the dust lies on its narrow top. It leads both ways where the slab touches the next block, and only up on the open side.

**Upright and mixed slabs**
- Every slab can stand upright, without extra items or recipes.
- Two different slabs share one block space, lying or upright. Each half is mined on its own.

## Controls

| Action | Control |
|---|---|
| Switch between lying and upright slabs | V with a slab in the hand |
| Place a second slab of another material | click the open side, also while sneaking |
| Place a fence as usual next to another one | sneak |
| Open the settings | Mod Menu, or a key that you choose in the controls (not set by default) |

## Settings

The menu can be opened in the main menu, in a world, and on a server.

- **Place normally** switches the mod off for the blocks you place yourself. What is already built stays.
- **Functions** can be switched off one by one. This only stops new blocks from being placed that way.
- **Blocked blocks** are left alone by the mod: a block (`minecraft:candle`), a whole mod (`somemod:*`), or a tag (`#minecraft:candles`).

On a server, players only see the functions that are active there. The server decides with `config/wellplaced.json` (`/reload` reads it again)
or with game rules, which are written into the file:

| Game rule | Function |
|---|---|
| `wellplaced:small_blocks` | several small blocks per block space |
| `wellplaced:fence_rows` | two rows of fences per block space |
| `wellplaced:slab_seating` | blocks sit on slabs without a gap |
| `wellplaced:stair_seating` | blocks sit on stairs without a gap |
| `wellplaced:slab_stacking` | full blocks and slabs on slabs |
| `wellplaced:mixed_slabs` | two different slabs per block space, lying or upright; if it is off, lying slabs also do not stack without a gap |
| `wellplaced:vertical_slabs` | upright slabs |
| `wellplaced:half_step_redstone` | redstone dust over half steps |
| `wellplaced:water_above_slabs` | water on top of upper slabs |

Example: `/gamerule wellplaced:small_blocks false`

## Other mods

- **WorldEdit** works, but it only knows the main block of a block space. Copying, moving, and undoing lose further small blocks, second halves,
  and heights. Single upright slabs are copied and rotated correctly. `//set` and `//replace` with another block remove everything in the block space.
- **Not together with** Slabbed, Vertical Slabs, and Olafs Relatively Placed Blocks. This mod replaces them. Their blocks are not converted.

## Worlds without the mod

Make a backup first. If you remove the mod, one normal block stays in every block space. All further small blocks, second halves, and upright
slabs are gone, and lowered blocks return to their normal height.

## Known limits

- Signs, heads, chests, doors, tall plants, carpets, rails, redstone dust, and pressure plates sit on slabs, but do not share a space.
- Full blocks on stairs stay in the normal grid.
- With the experimental minecart movement, minecarts do not follow the height of lowered rails exactly.
- Water next to a lowered block can show a gap at its side.
- A leash cannot be tied to a fence that is the second one in its block space.
- A fence that stands on a slab does not move aside for other blocks.

## Ideas

Some of the ideas come from these mods. The code was written from scratch, and there is no connection to their authors.

- [Olafs Relatively Placed Blocks](https://modrinth.com/mod/olafs-relatively-placed-blocks) by Lukeolafp
- [Slabbed](https://modrinth.com/mod/slabbed) by Peetsa

## License

Copyright (c) 2026 Red05Jack. Licensed under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), see [LICENSE](LICENSE).

- **Allowed:** using, changing, and sharing the code and all other contents.
- **Required:** name Red05Jack as the author, link to https://github.com/Red05Jack/Well-Placed and to the license, and say what you changed.
- **Forbidden:** any commercial use, such as selling the mod or a changed version of it.

This is only a summary, the text in `LICENSE` applies.

---

# Deutsch

Eine Fabric-Mod für Minecraft 26.4.1. Kleine Blöcke teilen sich einen Blockplatz, alles sitzt ohne Lücke auf Stufen (Slabs) und Treppen, und jede
Stufe kann senkrecht stehen. Das gilt für die Blöcke des Spiels und aller anderen Mods. Eigene Texturen enthält die Mod nicht.

Server und alle Spieler brauchen die Mod, dazu Fabric API. Mod Menu ist optional.

## Funktionen

**Kleine Blöcke**
- Bis zu vier kleine Blöcke (Kerzen, Töpfe, Blumen, Laternen, Knöpfe, Fackeln ...) teilen sich eine Seite eines Blocks. Die Form entscheidet, ob
  ein Block klein ist, deshalb geht das auch mit anderen Mods.
- Hebel, Wandfackeln, Zäune, Mauern, Scheiben, Gitter und Zauntore brauchen zwei der vier Plätze.
- Sie stehen natürlich verteilt wie Seegurken, mit mindestens einem Pixel Abstand, wenn der Platz reicht. Die angeklickte Stelle bestimmt die
  Richtung. Zwei Hebel stehen immer nebeneinander, und auf einem Absatz oder einer halben Seite liegen sie der Länge nach.
- Jeder Block behält seine Hitbox und sein Verhalten: Licht, Redstone, Wachsen, Oxidieren, Beute.
- Blöcke auf einem kleinen Block stehen genau darüber, auch auf Stufen und Treppen: Ketten, Endstäbe, Laternen, Zäune und volle Blöcke.

**Zäune, Mauern, Scheiben, Gitter und Tore**
- Zwei Reihen passen in einen Blockplatz, nie mehr. Sie haben feste Plätze in der Mitte jeder Hälfte. Nur Ecken, um die beide Reihen nebeneinander
  herumlaufen, nutzen schräge Plätze.
- Ein Zaun ist immer der Hauptblock, egal was zuerst stand. Shader behandeln ihn deshalb als Zaun und nicht wie die Blume daneben.
- Ein Zaun rückt zur Seite, wenn daneben ein kleiner Block gesetzt wird. Ecken von Scheiben und Zäunen bleiben sauber, egal was zuerst stand.

**Stufen und Treppen**
- Blöcke sitzen ohne Lücke auf Stufen und auf beiden Absätzen von Treppen. Volle Blöcke und Stufen lassen sich auf Stufen stapeln.
- Ein Block kommt dorthin, wo du hinzielst: Nur ein Klick auf die Stufe senkt ihn ab. An einer Wand oder Decke behält er die normale Höhe, neben
  einem abgesenkten Block übernimmt er dessen Höhe. Was einen Boden braucht, etwa Schienen und Teppiche, sitzt immer auf der Stufe.
- Schienen, Loren, Rahmen, Gemälde, Schnee, Pfeile und Leinen beachten die echte Höhe. Kolben nehmen die Höhe und alle kleinen Blöcke mit.
- Ein Wassereimer auf einer oberen Stufe gießt das Wasser darüber. Beim Schleichen kommt es in die Stufe.
- Redstone-Staub verbindet sich über halbe Stufen in beide Richtungen. Obere Stufen leiten wie im normalen Spiel nur hinauf.
  Auf einer senkrechten Stufe liegt der Staub auf der schmalen Oberseite. Wo sie den nächsten Block berührt, leitet er in beide Richtungen, an der
  offenen Seite nur hinauf.

**Senkrechte und gemischte Stufen**
- Jede Stufe kann senkrecht stehen, ohne eigene Items oder Rezepte.
- Zwei verschiedene Stufen teilen sich einen Blockplatz, liegend oder senkrecht. Jede Hälfte wird einzeln abgebaut.

## Bedienung

| Aktion | Steuerung |
|---|---|
| Zwischen liegenden und senkrechten Stufen wechseln | V mit einer Stufe in der Hand |
| Zweite Stufe aus anderem Material setzen | offene Seite anklicken, auch beim Schleichen |
| Zaun wie gewohnt neben einen anderen setzen | schleichen |
| Einstellungen öffnen | Mod Menu oder eine selbst gewählte Taste (ab Werk nicht belegt) |

## Einstellungen

Das Menü lässt sich im Hauptmenü, in einer Welt und auf einem Server öffnen.

- **Normal platzieren** schaltet die Mod für deine eigenen neuen Blöcke ab. Gebautes bleibt.
- **Funktionen** lassen sich einzeln abschalten. Das verhindert nur neues Setzen.
- **Gesperrte Blöcke** lässt die Mod in Ruhe: ein Block (`minecraft:candle`), eine ganze Mod (`somemod:*`) oder ein Tag (`#minecraft:candles`).

Auf einem Server sehen Spieler nur die Funktionen, die dort aktiv sind. Der Server entscheidet über `config/wellplaced.json` (`/reload` liest sie
neu) oder über Spielregeln, die in die Datei geschrieben werden:

| Spielregel | Funktion |
|---|---|
| `wellplaced:small_blocks` | mehrere kleine Blöcke pro Blockplatz |
| `wellplaced:fence_rows` | zwei Zaunreihen pro Blockplatz |
| `wellplaced:slab_seating` | Blöcke sitzen ohne Lücke auf Stufen |
| `wellplaced:stair_seating` | Blöcke sitzen ohne Lücke auf Treppen |
| `wellplaced:slab_stacking` | volle Blöcke und Stufen auf Stufen |
| `wellplaced:mixed_slabs` | zwei verschiedene Stufen pro Blockplatz, liegend oder senkrecht; ist sie aus, stapeln sich auch liegende nicht mehr ohne Lücke |
| `wellplaced:vertical_slabs` | senkrechte Stufen |
| `wellplaced:half_step_redstone` | Redstone-Staub über halbe Stufen |
| `wellplaced:water_above_slabs` | Wasser oben auf oberen Stufen |

Beispiel: `/gamerule wellplaced:small_blocks false`

## Andere Mods

- **WorldEdit** funktioniert, kennt aber nur den Hauptblock eines Platzes. Beim Kopieren, Verschieben und Rückgängigmachen gehen weitere kleine
  Blöcke, zweite Hälften und Höhen verloren. Einzelne senkrechte Stufen werden richtig kopiert und gedreht. `//set` und `//replace` mit einem anderen
  Block entfernen alles an dem Platz.
- **Nicht zusammen mit** Slabbed, Vertical Slabs und Olafs Relatively Placed Blocks. Diese Mod ersetzt sie. Deren Blöcke werden nicht umgewandelt.

## Welten ohne die Mod

Vorher eine Sicherung machen. Wird die Mod entfernt, bleibt an jedem Blockplatz ein normaler Block stehen. Alle weiteren kleinen Blöcke, zweiten
Hälften und senkrechten Stufen sind weg, und abgesenkte Blöcke stehen wieder auf normaler Höhe.

## Bekannte Grenzen

- Schilder, Köpfe, Truhen, Türen, hohe Pflanzen, Teppiche, Schienen, Redstone-Staub und Druckplatten sitzen auf Stufen, teilen sich aber keinen Platz.
- Volle Blöcke auf Treppen bleiben im normalen Raster.
- Mit der experimentellen Lorenbewegung folgen Loren der Höhe abgesenkter Schienen nicht genau.
- Wasser neben einem abgesenkten Block kann an der Seite eine Lücke zeigen.
- Eine Leine lässt sich nicht an einen Zaun binden, der als zweiter in seinem Blockplatz steht.
- Ein Zaun auf einer Stufe rückt nicht für andere Blöcke zur Seite.

## Ideen

Manche Ideen stammen von diesen Mods. Der Code ist selbst geschrieben, und es gibt keine Verbindung zu den Autoren.

- [Olafs Relatively Placed Blocks](https://modrinth.com/mod/olafs-relatively-placed-blocks) von Lukeolafp
- [Slabbed](https://modrinth.com/mod/slabbed) von Peetsa

## Lizenz

Copyright (c) 2026 Red05Jack. Lizenziert unter [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/deed.de), siehe [LICENSE](LICENSE).

- **Erlaubt:** den Code und alle anderen Inhalte nutzen, verändern und weitergeben.
- **Pflicht:** Red05Jack als Autor nennen, https://github.com/Red05Jack/Well-Placed und die Lizenz verlinken und Änderungen angeben.
- **Verboten:** jede kommerzielle Nutzung, zum Beispiel der Verkauf der Mod oder einer veränderten Version.

Das ist nur eine Zusammenfassung, es gilt der Text in `LICENSE`.
