package at.redi2go.photonics.client.config;

/** Handle for unregistering a Photonics configuration observer. */
@FunctionalInterface
public interface PhListener {
    void unregister();
}
