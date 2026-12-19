# Moonvale Cosmetics (Fabric mod)

The small in-game mod the launcher adds when you play Minecraft **1.21.11**. It draws Moonvale capes, hats and wings, and puts a moon (☽) before the names of Moonvale players, both above their heads and in the Tab list.

- **Client only, no Fabric API needed.** It uses mixins only, so it works next to the FPS-boost mods.
- **Off unless the launcher gives it a server.** The launcher passes `-Dmoonvale.server=<address>`. With no address, the mod does nothing.
- **Only shows pictures.** It asks the Moonvale server what nearby players wear, sending only their Minecraft UUIDs, then downloads the PNG textures and models. It never writes files or runs anything from the server.

## Build it

You need JDK 21 and Gradle 9.

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.11"
gradle --no-daemon build
Copy-Item build\libs\moonvale-cosmetics-0.1.0.jar ..\src-tauri\resources\moonvale-cosmetics.jar
```

The launcher bundles `src-tauri/resources/moonvale-cosmetics.jar`. Rebuild and copy it after changing the mod.

## Where things are

| File | What it does |
| --- | --- |
| `CosmeticStore` | Fetches who wears what (cached about 2 minutes) and downloads textures in the background |
| `CosmeticModel` | Reads Blockbench "Java Block/Item" models (already cleaned by the server) |
| `CosmeticLayer` | Draws hats on the head and wings on the back |
| `WingMotion` | Wing animation: folded while standing, open while walking, flapping in the air |
| `MoonvaleMark` | The moon before names |
| `mixin/AvatarRendererMixin` | Adds the layer, swaps in Moonvale capes and adds the name mark |

## Testing tip

Set the environment variable `MOONVALE_DEV_SHOWCASE=1` before starting the game from a dev build. The camera then switches between front and back third-person views, and you can see your own name tag. This makes it easy to check cosmetics without a second player.
