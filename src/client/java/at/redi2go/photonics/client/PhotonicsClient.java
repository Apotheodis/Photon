package at.redi2go.photonics.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Temporary client bootstrap only.
 *
 * Iris/Sodium mixins, renderer setup, voxel passes, ReSTIR GI, and denoising
 * are intentionally not registered until their 26.3 APIs are ported.
 */
public final class PhotonicsClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Photonics.LOGGER.warn(
            "Photonics client scaffold initialized; no rendering hooks are active."
        );
    }
}
