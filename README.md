# In-Game Edit

A Fabric mod for Minecraft 26.4.1 that records your best moments while you play and turns them into a beat-synced edit, right inside the game.

![Frames from an edit](docs/preview.jpg)

## Install

1. Install Fabric Loader and Fabric API for Minecraft 26.4.1. It needs Java 25, which the launcher brings along.
2. Put `ingame-edit-mc26.4.1-1.4.0.jar` into the `mods` folder.

The mod is client-side only. It works in singleplayer and on servers.

For Minecraft 1.21.11, use [version 1.3.0](https://github.com/mcservermods/ingame-edit/releases/tag/v1.3.0).

## Use

| Key | What it does |
| --- | --- |
| J | Play your edit (Escape closes it) |
| K | "Clip that!" Saves what just happened (the last two seconds, unless you change it) |
| U | Your clips: edit, sort or delete them, and pick a style |
| S | While an edit plays: save it as a video |

You can change J, K and U under Options > Controls > Key Binds > In-Game Edit.

These moments are clipped automatically: melee kills, critical hits, mace smashes, totem pops, explosions close to you, and your own death. The best seven are kept until you close the game. If there are none yet, the edit uses your last few seconds.

On a server the game keeps running while an edit plays, so watch it somewhere safe.

## Pick a style

Press U and click **Styles**. The cards show what each style does to your own clips, and **Listen** plays its song.

![The six styles](docs/styles.jpg)

| Style | What it is like |
| --- | --- |
| Phonk | Cowbells, heavy bass and wild colours |
| Hyper | Very fast, bright and loud |
| Epic | Like a film trailer, with big drums and black bars |
| Midnight | Slow and dreamy, with a quiet piano |
| Drill | Dark and shaky, with a sliding bass |
| Arcade | Big pixels and the sound of an old console |
| Surprise me | A different style every time |

Each style has its own song, cuts, colours and words. The words change with every edit; **New words** after an edit plays it again with others. All songs were made for this mod.

## Edit your clips

Press U and click **Edit** under a clip. The preview shows it with the real effects.

![The clip editor](docs/editor.jpg)

- **Film strip:** drag the white ends to trim the clip, and the red line to the moment that should land on the beat.
- **Words:** type your own, get a random phrase with **New words**, or turn them off.
- **Speed, look, zoom and flip:** from slow motion to 3x, in nine looks.
- **Favorite:** plays where the music hits hardest, and new clips never replace it.

With **<** and **>** you decide the order of the clips. **Delete** can be undone until you go back to the game.

## Change how much is recorded

Press U and click **Settings**. You can record up to 10 seconds before and 10 seconds after each highlight. Longer clips need more video memory, so the screen tells you how many of them fit. The change applies to new clips.

## Save it as a video

When an edit ends, click **Download video**, or press S at any time while it plays. The edit is saved to your Downloads folder as an `.mp4` with its music, at 60 fps and up to 1920x1080, in the shape of your game window. For an upright video, make the window tall before you save. Saving takes about half a minute; Escape cancels it.

This uses the video encoder that is part of Windows, so it does not work on macOS and Linux.

## Use your own songs

Click **Styles** and drop `.mp3`, `.ogg` or `.wav` files onto the window, or put them into `config/ingame-edit`. Then choose one with the **Song** button. The mod finds the tempo and the drop by itself.

If the timing is off, set these in `config/ingame-edit/settings.json` and restart the game:

- `songBpm`: the tempo of the song
- `songStart`: the second of the song where the edit starts. The drop comes 8 beats later, or 12 with Hyper.

## Settings

Most of these are in the game under U > **Settings**. The rest are in `config/ingame-edit/settings.json`, which is read when the game starts:

| Setting | Default | Meaning |
| --- | --- | --- |
| `autoClip` | `true` | Clip highlights without pressing K |
| `words` | `true` | Big words over the clips |
| `reduceFlashes` | `false` | Tones down flashes, colour inversion and shaking |
| `volume` | `1.0` | Volume of the edit, on top of the game's master volume |
| `clipHeight` | `360` | Resolution of the clips. Higher is sharper and needs more video memory |
| `clipFps` | `30` | Recorded frames per second |
| `maxClips` | `7` | Number of highlights to keep |
| `secondsBefore`, `secondsAfter` | `1.25`, `0.75` | How much to record before and after a highlight |
| `style` | `phonk` | Style of the edit, `surprise` for a different one every time |
| `song` | empty | `own` for the style's song or the name of a file. Empty means the first file in the folder, or the style's song if there is none |
| `myOrder` | `false` | Play clips in your order instead of putting the best ones at the drop |
| `videoFolder` | empty | Folder for saved videos. Empty means your Downloads folder |

With the defaults, recording uses up to about 470 MB of video memory at 16:9. It never uses more than about 1.2 GB.

**Warning:** edits contain fast flashing lights. Turn on `reduceFlashes` if you are sensitive to them.

## Build

`gradlew build` creates the mod in `build/libs`. It needs JDK 25. `gradlew runClientGameTest` plays the game automatically and tests the mod.

MP3 decoding uses [JLayer](https://mvnrepository.com/artifact/javazoom/jlayer) (LGPL), which is bundled unchanged.