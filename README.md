# In-Game Edit

A Fabric mod for Minecraft 1.21.11 that records your best moments while you play and turns them into a beat-synced edit, right inside the game.

![Frames from an edit](docs/preview.jpg)

## Install

1. Install Fabric Loader and Fabric API for Minecraft 1.21.11.
2. Put `ingame-edit-mc1.21.11-1.2.0.jar` into the `mods` folder.

The mod is client-side only. It works in singleplayer and on servers.

## Use

| Key | What it does |
| --- | --- |
| J | Play your edit (Escape closes it) |
| K | "Clip that!" Saves the last second and a half |
| U | Your clips: look at them and delete the ones you don't want |
| S | While an edit plays: save it as a video |

You can change J, K and U under Options > Controls > Key Binds > In-Game Edit.

These moments are clipped automatically: melee kills, critical hits, mace smashes, totem pops, explosions close to you, and your own death. The best seven are kept until you close the game. If there are none yet, the edit uses your last few seconds.

On a server the game keeps running while an edit plays, so watch it somewhere safe.

## Delete clips

Press U, or click **Your clips** in the menu after an edit. Every clip has a **Delete** button. You can undo it until you leave the screen; after that the clip is gone for good and no longer appears in your edits.

## Save it as a video

When an edit ends, click **Download video**, or press S at any time while it plays. The edit is saved to your Downloads folder as an `.mp4` with its music, at 60 fps and up to 1920x1080, in the shape of your game window. For an upright video, make the window tall before you save. Saving takes about half a minute; Escape cancels it.

This uses the video encoder that is part of Windows, so it does not work on macOS and Linux.

## Use your own song

Put one `.mp3`, `.ogg` or `.wav` file into `config/ingame-edit`. The mod finds the tempo and the drop by itself, and picks up a new file the next time you press J. Without a song it plays a built-in track.

If the timing is off, set these in `config/ingame-edit/settings.json` and restart the game:

- `songBpm`: the tempo of the song
- `songStart`: the second of the song where the edit starts. The drop comes 8 beats later.

## Settings

`config/ingame-edit/settings.json`, read when the game starts:

| Setting | Default | Meaning |
| --- | --- | --- |
| `autoClip` | `true` | Clip highlights without pressing K |
| `words` | `true` | Big words over the clips |
| `reduceFlashes` | `false` | Tones down flashes, colour inversion and shaking |
| `volume` | `1.0` | Volume of the edit, on top of the game's master volume |
| `clipHeight` | `360` | Resolution of the clips. Higher is sharper and needs more video memory |
| `clipFps` | `30` | Recorded frames per second |
| `maxClips` | `7` | Number of highlights to keep |
| `videoFolder` | empty | Folder for saved videos. Empty means your Downloads folder |

With the defaults, clips use up to about 370 MB of video memory at 16:9.

**Warning:** edits contain fast flashing lights. Turn on `reduceFlashes` if you are sensitive to them.

## Build

`gradlew build` creates the mod in `build/libs`. `gradlew runClientGameTest` plays the game automatically and tests the mod.

MP3 decoding uses [JLayer](https://mvnrepository.com/artifact/javazoom/jlayer) (LGPL), which is bundled unchanged.