# Pro Vizadian Universal Plugin & Resource Compatibility

## 1. Security & Sandboxing Architecture

- **No Arbitrary Desktop Binaries**: Pro Vizadian explicitly does **not** load desktop Adobe Photoshop C++ SDK `.8bf`/`.dll`, desktop GIMP `.exe`/`.so`, or desktop Krita binary plugins onto Android tablets.
- **Universal Pro Vizadian Plugin API v2**:
  - Capability permissions (`READ_CANVAS`, `MODIFY_PIXELS`, `ADD_BRUSHES`, `MODIFY_PALETTE`, `EXPORT_FILES`, `NETWORK_HTTP`).
  - API version gate (`minApiVersion <= CURRENT_PLUGIN_API`).
  - **Restricted Mode** blocks any plugin declaring `NETWORK_HTTP`.
  - **Crash Isolation**: `PluginSandboxManager.executePixelPlugin` catches `Throwable` inside a bounded execution boundary and reports `BlockedOrFailed` without terminating the studio.
  - Supports installing `.pvplugin` / `.procraft-plugin` portable JSON manifest packages via Android document picker.

## 2. Resource & Format Interoperability Status

| Ecosystem | Supported in Pro Vizadian | Explicit Non-Claims |
| :--- | :--- | :--- |
| **OpenRaster (`.ora`)** | Full ZIP + `stack.xml` import & export (layer names, groups, opacity, visibility, `svg:*` blend modes, `mergedimage.png`, thumbnail) | Native `.kra`-only adjustment/vector layers outside `.ora` spec are not parsed |
| **GIMP (`.gbr`)** | Imports `.gbr` header spacing/width into editable Texture brush presets | Native C `libgimp` UI executables are not executed |
| **Adobe Photoshop (`.abr`, `.aco`)** | Imports `.aco` v1/v2 RGB colour swatches & `.abr` metadata brush tips | UXP JS panels and compiled `.8bf` native filters are not executed |
| **Pro Vizadian / Swatches / Export** | `.pvbrush`, `.swatches`, `.png`, `.webp` (`WEBP_LOSSY`), `.jpg`, `.pdf`, `.svg` | Editable SVG vector paths remain rasterized inside the SVG container |
