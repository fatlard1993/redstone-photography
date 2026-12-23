# Redstone Photography - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Source Map

| File | What is in it |
|---|---|
| `Main.java` | Registration, Pandorical content sync, and the events: using a cauldron, hitting a photograph, tracking frames and developing film |
| `CameraItem.java` | Taking a picture in hand: asks the shooter's client through Pandorical's `capture()`, then exposes a film and saves the file; loading it as a bundle loads; setting it down |
| `Roll.java` | The film in a camera, in hand or placed: blank film and the exposures, sixteen spaces shared |
| `CameraBlock.java` | The camera set down: facing, firing on a rising redstone signal, film in and out by hand |
| `CameraBlockEntity.java` | A placed camera's roll and owner; asks the nearest capable client to draw from the lens; drops as a camera |
| `Film.java` | Exposed film as an item: the picture's id, who took it and its `Proof` |
| `Shutter.java` | What is in a picture: every subject near, judged for frame, distance and what stands in the way, and why one that was in sight did not count |
| `Proof.java` | What the shutter settled, the taker's UUID and the subjects' ids, carried from exposure to print |
| `Subject.java`, `Subjects.java` | A subject read from `data/*/photo_subject/`, and all of them; the format is [docs/subjects.md](docs/subjects.md) |
| `Albums.java` | Every player's pages and the requests they are carrying, saved with the world |
| `AlbumItem.java`, `AlbumScreen.java` | The album in hand, and its pages |
| `Photos.java` | The picture files in the world folder and the `Shot` beside each, and printing one onto maps: scaled, then dithered into map colours |
| `Darkroom.java` | Whether a cauldron stands in a darkroom: no sky light, and only safelights reaching it |
| `Developing.java` | Film floating in a cauldron as it develops, checked every second, and the photograph it becomes |
| `Prints.java` | Photographs as items and on walls: hanging, fitting, taking down |
| `PhotographItem.java` | The photograph item, hung on the wall it is used against |
| `integration/DarkroomLessons.java` | With Village Quests loaded, the librarian's four camera lessons through its `LessonApi`; the last checks for a placed camera near the player holding an exposure |
| `integration/PhotoRequests.java` | With Village Quests 1.3.0 or later loaded, a librarian asking for a photograph, through `QuestRegistry` |
| `mixin/ItemFrameAccessor.java` | Setting an item frame fixed, which vanilla only does from saved data |
| `generate_textures.py` | Draws the item sprites and the mod icon |

## Taking a picture

The camera asks for a 512 square through `PandoricalApi.capture()`, and the shooter's client takes it: it hides the HUD as F1 does, waits for a frame drawn without it, reads that frame back as F2 does, crops the middle square and sends it as a PNG in slices. The film is spent only when the picture arrives, and onto the camera it was taken with, found by identity, so a declined or lost capture, or a camera put away in the meantime, costs nothing. The file is kept at `<world>/redstone-photography/<id>.png`, and the exposure in the camera carries the id until it is taken out as exposed film. Beside it, `<id>.json` is a `Photos.Shot`: dimension, block position and yaw (the shooter's, or a placed camera's own block and facing), who took it and when in epoch milliseconds. It sits beside the file rather than in the item so that `Photos.shots(server)` can list every photo without the items that carry it, which is what Web Map's photo layer reads; photos from before it was recorded have no `.json` and are not listed.

The film in a camera is a `Roll` in the camera's custom data, or in a placed camera's block entity: a count of blank film and a list of exposures. Loading in the inventory is `overrideStackedOnOther` and `overrideOtherStackedOnMe`, as a bundle's; the client's stand-in item does not know them, so it predicts a plain swap and the server's correction follows.

A placed camera fires on a rising signal, held in `triggered` as a dispenser holds it. The server cannot draw the world, so it asks the nearest player tracking the camera's chunk whose client takes viewpoint captures (Pandorical 15.22) to draw from just past the lens, through `capture().request(player, side, eye, yRot, xRot)`. That client draws off screen; see Pandorical's DEVELOPMENT.md. The block drops itself with its roll from `preRemoveSideEffects`, so it has no loot table.

## What is in a picture

`Shutter` decides on the server as the capture is asked for, from the server's own eye position and rotation; the client's picture is never looked at. It judges every picture as 70 degrees across. That is exact for a placed camera, which is always drawn at 70. For one from the hand it is a guess: a client's field of view and zoom are never sent, and 70 is the game's default. At a narrower setting something near the edge can count and be just outside the picture; at a wider one it can be in the picture and not count. The server is not told about third person either, so a picture taken from behind or in front of the player is judged from their eyes.

A creature is sampled at 36 points a little inside its bounding box. All of them must be in frame, so one cut off by the edge does not count, unless it is too big to fit from there and the middle of the view lands on it. A third must have nothing solid between them and the camera. And its outline, the box as seen from the camera, must fill a 225th of the picture, which is what sets how far off it may be: 7 blocks for a fox, 14 for an enderman. A subject's `within` takes the place of that. What hides is a block with a visual shape, by its outline: not its collision shape, which makes a fence half a block too high.

A subject counts or is missed; a creature with no point in sight is neither, so the message never gives away what is behind a wall.

The answer is a `Proof` in the item's custom data beside the photo's id, written by film, camera, tray, print and each tile of a hung print, and `subjects` in the photo's `.json`. An item from before has no proof and reads as `Proof.NONE`; a `.json` from before reads with null `subjects`.

## Requests

Village Quests forgets its quests at a stop, so `Albums` holds each request taken on, and `PhotoRequests` puts them back as their player joins (`keptByItsMod` and `QuestRegistry.resume`). A request met is remembered with the photo that met it, and that subject is not asked of that player again.

## Darkroom

Light is followed back from the block above the cauldron the way block light spreads: a level lost each block, more through what dims it, and stopped by what it cannot pass (`getLightDampening` of 15). Any block found whose light would still be above nought on arriving, and which is not in `redstone-photography:safelights`, spoils the room. Sky light is read directly; the room must also have some block light, which by then can only be redstone light.

## Developing

A film in a cauldron is an item display tagged `redstone-photography.developing`, floating at the water's surface and holding the film with the game time it went in. Displays persist, so developing film survives a restart. Each one loaded is checked once a second: the cauldron gone or emptied gives the film back; daylight or any light but a safelight reaching it loses the film (the room going dark does not); ten seconds in, the photo is printed onto four fresh locked maps and the photograph pops out.

## Printing

A print is 256 map pixels square, two maps by two. The picture is box-averaged down to that and Floyd-Steinberg dithered onto every colour a map can show (each base colour at all four brightnesses), matched by redmean distance, each pixel held inside 0 to 255 as the error reaches it; an unclamped error runs off past the palette in a dark or blown-out picture, where redmean's weights turn negative and pick bright red.

The photograph item's icon shows the print in small: `Photos.thumbnail` averages its maps down to 44 cells square and matches each to the nearest map colour, inside a four-cell paper border, under `redstone-photography:thumbnail` in its custom data. Pandorical's `pandorical:picture` item model draws it over the sprite from `pandorical/items_v2/photograph.json`; a client without Pandorical 15.35.1 shows the plain sprite. It is built from the maps, not the file, so a photograph taken down from a wall gets one too.

## On a wall

As MC Paint hangs a painting: one invisible, fixed item frame per block, each holding its map, tagged `redstone-photography.photograph` and sharing a group id in the map's custom data, which is how hitting any one of them finds the rest. A server tick every second checks each tracked photograph and takes down any whose wall has gone.

## Testing

`src/gametest` takes a picture through a real client, end to end: film clicked onto the camera, the camera clicked, the exposure taken out and the file checked; the camera set down and fired by a redstone block, its picture checked for what is ahead of the lens; a darkroom built and a torch in it caught, the film developed and the print hung. Its last frame, `build/run/clientGameTest/screenshots/photograph-on-wall.png`, is the readme's picture; copy it to `screenshots/` when it changes. `InThePicture` checks what counts as in a picture, and `LibrarianAsks` the subject files, the requests, the album and items saved by older versions. Run it under xvfb:

```
xvfb-run -a -s "-screen 0 2048x1152x24" ./gradlew runClientGameTest
```

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).
