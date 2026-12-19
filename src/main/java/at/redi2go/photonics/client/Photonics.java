package at.redi2go.photonics.client;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Temporary 26.3 bootstrap only.
 *
 * The original Photonics initialization and rendering code is not yet
 * migrated from the recovered 1.21.11 binary.
 */
public final class Photonics implements ModInitializer {
    public static final String MOD_ID = "photonics";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.warn(
            "Photonics 26.3 port scaffold loaded; rendering features are not implemented yet."
        );
    }
}
