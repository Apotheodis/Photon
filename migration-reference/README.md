# Photonics 1.21.11 recovered source — migration reference

> **Not a Minecraft 26.3 implementation. Not included in the active Gradle source set.**

This directory documents the recovered Photonics 0.3.4 source baseline for migration work on the separate **Photonics — Minecraft 26.3 Fabric Port by DissipateIn**. The original author and creator is **Redi2Go**. Original project: https://github.com/Redi2Go/PhotonicEngine

## Obtain the recovered archive

The verified clean recovery is published as the GitHub Actions artifact **photonics-26.3-recovered-source** from workflow run [#5](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50467211408). Download it from that run's Artifacts section and use the clean inner ZIP. The artifact is currently scheduled to expire on **2027-01-02**.

- Recovery workflow source commit: `42fef095221bb6302fea6e776ee39c3520f27f67`
- GitHub artifact ID: `17301577042`
- Outer Actions artifact size: 420,744 bytes
- Outer artifact SHA-256: `ef7bc1b28ff4da953738fb48557103317a8309e7a17c03dcf295a3ccc5178de4`
- Clean inner source ZIP: 501,388 bytes
- Clean inner source ZIP SHA-256: `a0deefd0ca8e3a105c30b8af3b220480652a1b92e1be829cc428c5f3ce94231a`

The inner archive has 340 ZIP entries (282 files): 142 Java files, 88 shader files, and 27 `.vox` resources. Java source and runtime resources remain in their separate original source/resource trees.

## How to use this reference

1. Keep the recovered archive outside `src/main/java` and `src/main/resources` until each file has been migrated and reviewed.
2. Use the inventory in [MIGRATION_INVENTORY.md](MIGRATION_INVENTORY.md) to prioritize mapping and API work.
3. Translate intermediary Minecraft identifiers and update changed APIs before importing code into the active source set.
4. Revalidate every Iris and Sodium hook against the exact 26.3 dependency versions in the build.
5. Treat all shader resources as source candidates only; compile and runtime-test them before enabling them.

Vineflower output is decompiled source, not the author's original source checkout. Decompiler artifacts and incomplete/unsupported branches must be reviewed rather than copied blindly.

## Authorization and attribution

This migration is governed by the signed `Port_Authorization.txt` in the repository. Preserve all of its conditions, including:

- prominent credit to **Redi2Go** as original author;
- a clear name distinguishing this work as the **Photonics 26.3 Fabric Port by DissipateIn**;
- a visible link to the original project;
- strictly non-commercial use (no sale, lease, monetization, paywall, ad-gate, or monetized link shortener);
- Redi2Go's retained intellectual-property ownership and revocation rights.

If authorization is terminated, public source and distribution must be removed as required by the agreement. This README does not expand the granted rights.

## Current port status

The 26.3 scaffold is build-verified, but its entrypoints remain no-op placeholders. The recovered 1.21.11 implementation has **not** been migrated, compiled, shader-validated, or launched on Minecraft 26.3. No functional-port claim is made.
