---
name: jetpack-xr
description: Jetpack XR + Compose reference (Subspace, SpatialPanel, Orbiter, Volume, SceneCore, capability checks). Use when writing or reviewing spatial/XR UI code in Jarngreipr.
---

# Jetpack XR + Compose

Jetpack XR extends Compose into 3D space.

- **Permissions:** check for the needed capabilities first. Requires `SCENE_UNDERSTANDING`.
- **Setup:** `androidx.xr.compose:compose:1.0.0-alpha11`, `androidx.xr.scenecore:scenecore:1.0.0-alpha11` (declare in `gradle/libs.versions.toml`). minSdk 30, or override to 23 via the manifest.
- **Two modes:** Home Space (floating 2D window) and Full Space (owns the whole environment). Transition via `SpatialCapabilities`.
- **Core composables (inside `Subspace`):**
  - `Subspace`: partitions 3D space, can go anywhere in the UI tree, ignored on non-XR devices.
  - `ApplicationSubspace`: app-level only, top of the hierarchy.
  - `SpatialPanel(SubspaceModifier.width().height().depth())`: a floating window hosting regular Compose UI; supports `MovePolicy()` and `ResizePolicy()`.
  - `Orbiter(position = ContentEdge.Bottom, offset = 96.dp)`: floating controls attached to a panel.
  - `SpatialRow` / `SpatialColumn` / `SpatialBox`: arrange panels in 3D.
  - `Volume`: places SceneCore entities (glTF models) relative to the UI.
- **Always check capability:** `LocalSpatialCapabilities.current.isSpatialUiEnabled`, and fall back to 2D on non-XR devices.
- **Material 3 adapts:** wrap with `EnableXrComponentOverrides` (NavBar becomes an Orbiter, TopAppBar floats, dialogs get spatial elevation).
- **3D models:** `session.createGltfEntity("models/foo.glb")` placed inside a `Volume`.
- **`SubspaceModifier`** replaces `Modifier` for spatial elements: `.width()`, `.height()`, `.depth()`, `.offset()`.
