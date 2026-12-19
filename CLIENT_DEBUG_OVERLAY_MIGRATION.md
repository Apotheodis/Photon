# Client debug overlay migration

The 1.21.11 Photonics client registers a custom frame-time entry in the vanilla debug overlay. The 26.3 port now restores this diagnostic using the named debug-entry API and a client-only Mixin accessor for the vanilla `LocalSampleLogger`.

- `DebugScreenEntries.register` registers the Photonics frame-time entry.
- The entry reports last-frame, average, minimum, and maximum frame time over the latest 30 samples.
- An empty sample buffer is handled without indexing an invalid sample.
- `DebugScreenOverlayAccessor` reads the private `frameTimeLogger` field.
- The accessor is isolated in `photonics.client.mixins.json` and registered with a client environment filter.

The source API names were recovered from the 1.21.11 named-source baseline and ported to the Minecraft 26.3 named namespace. Java compilation checks symbol availability, but it does not prove that the accessor target field is present at runtime. A 26.3 client launch and debug-screen inspection are still required.

This diagnostic does not initialize the Photonics renderer or enable Iris/Sodium integration, voxel passes, ReSTIR GI, temporal/spatial reuse, or denoising.
