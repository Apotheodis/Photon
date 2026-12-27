# Photonics Renderer / Feature Parity Matrix — vs Photonics 0.3.4+1.21.11

Reference: Photonics 0.3.4+1.21.11 (Fabric, latest 1.21.11 release on Modrinth).
Port target: Minecraft 26.3, Iris 1.12.3, Sodium 0.9.4, Vitrail v0.13.0-beta, Java 25.
Status values: GREEN (verified in runtime leg 52137875570), PARTIAL (works, gaps known),
BLOCKED (needs an unverified API/assumption), TODO (not started).

## Verified baseline (runtime leg 52137875570, commit 3fc0301)

| Check | Vanilla/NONE | Iris nopack | Iris pack | Vitrail pack |
|---|---|---|---|---|
| Build | GREEN | GREEN | GREEN | GREEN |
| Vulkan startup / no fatal | GREEN | GREEN | GREEN | GREEN |
| Voxel checksum 256 sections | GREEN | GREEN | GREEN | GREEN |
| Occupied count ~1,048,551 | GREEN | GREEN | GREEN | GREEN |
| Chunk readback 4096/4096 (offsets 0, 4096, 12288, 69632) | GREEN | GREEN | GREEN | GREEN |

This only proves the CPU/GPU voxel pipeline and upload path end to end. It does
NOT prove renderer parity: no lighting, shadows, GI, or visual output is compared.

## Feature matrix (per renderer)

| Feature | Iris | Vitrail | Notes / block |
|---|---|---|---|
| Voxel render (core path) | PARTIAL | PARTIAL | Voxel data pipeline green; renderer wiring not exercised visually |
| Lighting (basic → passes) | TODO | TODO | basic_lightning.comp added, not integrated/dispatched |
| Shadows | TODO | TODO | shadow_probe.comp exists; not integrated |
| Traced light | TODO | TODO | traced_light.comp exists; not integrated |
| Occlusion / synthetic A/B | TODO | TODO | synthetic path exists in self-test only |
| ReSTIR GI / denoising | TODO | TODO | beyond current scope |
| Atomic storage images | BLOCKED | BLOCKED | capability unverified; must probe per backend before enabling |
| Compute pipeline dispatch (real shaders) | BLOCKED | BLOCKED | allocator creates pipelines but no Photonics kernels wired |
| Iris lifecycle integration | BLOCKED | BLOCKED | needs verified injection points, not old CompositeRenderer ctor |
| Resource teardown on resize/reload/shutdown | TODO | TODO | lifecycle primitive exists, not wired |
| Shader-pack reload handling | TODO | TODO | generation IDs exist, integration pending |

## Renderer-specific tracking

### Iris 1.12.3
- Integration must use validated 26.3 lifecycle phases (beginLevelRendering,
  renderShadows, beginHand, beginTranslucents, finalizeLevelRendering,
  finalizeGameRendering, destroy), not the old CompositeRenderer constructor.
- Do not take ownership of Iris render targets/passes/samplers.
- Track separately: storage-image atomic capability, compute dispatch, shader-pack reload.

### Vitrail v0.13.0-beta
- Same lifecycle/ownership rules; verify Vitrail exposes equivalent backend
  capabilities before assuming parity with Iris.
- Track separately: any capability gaps vs Iris, shader-stack differences from the
  1.21.11 reference (reference may use different Iris/Vitrail builds).

## Known caveat
The shader pins are 26.3 builds; the 1.21.11 reference may use different
Iris/Vitrail versions. Parity must account for shader-stack differences rather
than assuming identical stacks. Record the exact reference shader versions when
available.

## Next actions (ordered)
1. Probe per-backend capabilities (atomic images, storage buffers, compute) and
   record GREEN/BLOCKED per renderer.
2. Integrate one pass end to end (basic lightning) and add a visual/output check.
3. Build the per-renderer visual parity checklist against 0.3.4+1.21.11.
4. Track teardown/reload separately from activation.