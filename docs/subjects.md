# Adding a subject

A subject is something the album has a page for and a librarian may ask to see. Each is one JSON file, in a mod or a datapack:

```
data/<your namespace>/photo_subject/<name>.json
```

Nothing has to be registered, and neither mod has to depend on the other: without Redstone Photography the file is never read. Files are read again on `/reload`.

## A whole one

```json
{
  "name": "Forest Bear",
  "shows": {
    "type": "creature",
    "entity": ["beets-bears-justfatlard:black_bear", "beets-bears-justfatlard:brown_bear"]
  },
  "hint": "Black bears in the woods, brown bears in the pines.",
  "ask": [
    "Something's been at the hives, and everybody has a different idea of how big it was. I'd like one picture so they'll stop using their arms."
  ],
  "thanks": [
    "Smaller than they said. Bigger than I'd like."
  ],
  "standing": 10
}
```

## What each part is

| Key | Needed | What it is |
|---|---|---|
| `shows` | yes | What has to be in the picture. See below. |
| `name` | no | What the page is called: a string or a text component. Left out, it is the first creature's own name. Give one when there are several. |
| `hint` | no | Shown on the page: where to find it, or what to be careful of. |
| `ask` | no | What the librarian says when asking. One is picked at random. With none, the page is in the album and nobody asks. |
| `thanks` | no | What the librarian says on being shown it. One is picked at random. With none, they say something that suits anything. |
| `standing` | no | The least a village has to think of a player before its librarian asks. 0 if left out. 10 is trusted, 50 is esteemed. |

In `shows`:

| Key | Needed | What it is |
|---|---|---|
| `type` | yes | `"creature"`, the only one there is so far. |
| `entity` | yes | An entity type id, an entity type tag starting with `#`, or a list of either. Any one of them will do. |
| `within` | no | How near the camera has to be to the middle of it, in blocks, from 1 to 128. Best left out: the creature then has to fill enough of the picture, so a big one can be taken from further off. |

What counts is the same for every subject: see [What counts](album.md#what-counts). It goes by the creature's bounding box, at whatever size it is. The box has to fill about a 225th of the picture, which is a square a fifteenth of the picture's width. For something `w` blocks wide and `h` high that is about `10.7 × √(w × h)` blocks away.

## Good to know

- **A creature that isn't in the game is left out quietly.** If none of the ids in `entity` exists, there is no page and nobody asks. So a file may name another mod's creature without a dependency.
- **A key this version doesn't know leaves the whole file out**, with a line in the log saying which. That is so a subject written for a later version, at night, say, is not asked for without the night.
- A datapack can replace a subject by shipping a file at the same path.
- The lines are spoken by a villager. Village Quests' [dialogue guide](https://github.com/fatlard1993/village-quests/blob/main/DIALOGUE_WRITING_GUIDE.md) says how they talk: plainly, about their own lives, and never as somebody handing out tasks. `*A gesture*` goes between asterisks.
- What a photograph shows is recorded as the shutter goes, by the subject's id (`<your namespace>:<name>`). Renaming the file makes it a new subject, and photographs already taken don't show it.
