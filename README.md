# Redstone Photography

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/redstone-photography"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Take a picture of exactly what you see, or set the camera down and let redstone take it. Develop it in a cauldron in a room lit only by redstone, and hang the print on your wall.

![A photograph of a row of coloured wool hung on a stone brick wall, two blocks by two](screenshots/photograph-on-wall.jpg)

## How it goes

1. **Craft a camera** from obsidian, copper, an amethyst shard, a button and redstone, and **film** from paper and ink.
2. **Right-click with the camera.** It takes a picture of what is on your screen, without your hotbar, hand or crosshair, as a square from the middle of the view. Or **sneak and right-click a block** to set it down there, and **power it with redstone** to take a picture through its lens.
3. **Take the exposed film out**, and develop it in a **water cauldron** in a **darkroom**: no daylight, and every light that reaches the cauldron has to be redstone light.
4. **Right-click a wall with a photograph.** A photograph is two blocks by two.

Make a **Photo Album** from a book and a film, and it fills with the creatures you photograph.

With [Village Quests](https://github.com/fatlard1993/village-quests) installed, a librarian takes apprentices, and the four lessons are the camera's. A librarian may also ask to see a photograph of something out in the world, and hands it back once they have.

## Learn more

- [The camera](docs/camera.md): loading film, taking a picture, a camera set down and fired by redstone, and the recipes.
- [Developing and hanging](docs/developing.md): what makes a darkroom, how film develops and how it is spoiled, and hanging the print.
- [The album](docs/album.md): filling its pages, and what has to be in a picture for it to count.
- [The librarian will teach you](docs/librarian.md): the librarian's four lessons, and the photographs they ask to see.
- [Adding a subject](docs/subjects.md): for mod and datapack authors, a page in the album from one JSON file.

## For server owners

### On the server

Every picture taken is kept as a PNG, 512 pixels square, in the world folder under `redstone-photography/`, named by the picture's id. A film carries only that id until it is developed, so a picture can't be developed once its file has gone. Beside each PNG, a `.json` of the same name keeps where the picture was taken, which way the camera faced, who took it, when, and which of the album's subjects are in it; [Web Map](https://github.com/fatlard1993/web-map) pins photos on its map from these, and [Map++](https://github.com/fatlard1993/map-plus-plus)'s minimap marks where each was taken with a small white square, one for all the photos taken from the same block. The places are read once when the world opens, off the server's tick, and each new photo is added as it is kept.

The picture comes from a player's own client, the photographer's or, for a placed camera, the nearest player's. A modified client can send any picture it likes as a photograph. What a photograph counts as showing never comes from the picture: the server works that out from where the camera is and which way it faces.

The safelights are the block tag `redstone-photography:safelights`: redstone lamps, redstone torches and redstone ore. A datapack can add to it.

### Pandorical

Redstone Photography runs server-side, and needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical): the server will not load this mod without them. Pandorical syncs the items to connecting clients, and its client takes the pictures.

Players need Pandorical on their own game as well: a server running it turns away a Java game without it. It takes the pictures and shows the album as pages, and a recent enough one draws a placed camera's; a client that cannot is told so, or simply passed over. Photographs on walls are maps in invisible item frames, which every client already knows how to draw.

### Development

Installing is in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
