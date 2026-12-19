package at.redi2go.photonics.client.config.lights;

import at.redi2go.photonics.client.config.Variable;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Named definitions referenced from light groups using the *name syntax. */
public final class LightDefines {
    public static final LightDefines EMPTY = new LightDefines();
    Map<String, LightColor> colors = new LinkedHashMap<>();
    Map<String, LightIntensity> intensities = new LinkedHashMap<>();
    Map<String, LightRadius> radii = new LinkedHashMap<>();
    Map<String, LightFalloff> falloffs = new LinkedHashMap<>();

    public void setOwner(Variable.Owner owner) {
        if (colors == null) colors = new LinkedHashMap<>();
        if (intensities == null) intensities = new LinkedHashMap<>();
        if (radii == null) radii = new LinkedHashMap<>();
        if (falloffs == null) falloffs = new LinkedHashMap<>();
        assignOwners(colors, owner);
        assignOwners(intensities, owner);
        assignOwners(radii, owner);
        assignOwners(falloffs, owner);
    }

    private static void assignOwners(Map<String, ?> values, Variable.Owner owner) {
        for (Object value : values.values()) {
            if (value instanceof Variable<?> variable) {
                variable.setOwner(owner);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public <T> Optional<T> getValue(Variable.Type<T> type, String name) {
        Object value;
        if (type == LightColor.TYPE) {
            value = colors.get(name);
        } else if (type == LightIntensity.TYPE) {
            value = intensities.get(name);
        } else if (type == LightRadius.TYPE) {
            value = radii.get(name);
        } else if (type == LightFalloff.TYPE) {
            value = falloffs.get(name);
        } else {
            return Optional.empty();
        }
        return Optional.ofNullable((T) value);
    }
}
