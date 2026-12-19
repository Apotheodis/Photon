package at.redi2go.photonics.client.api;

import java.util.Arrays;
import java.util.List;

public enum AlphaMode {
    NONE(),
    BLOCK(new ShaderDefine("PH_USE_TRANSPARENCY", "")),
    VOXEL(new ShaderDefine("PH_USE_TRANSPARENCY", ""), new ShaderDefine("PH_FULL_TRANSPARENCY", ""));

    private final ShaderDefine[] defines;

    AlphaMode(ShaderDefine... defines) {
        this.defines = defines;
    }

    public void registerDefines(List<ShaderDefine> destination) {
        destination.addAll(Arrays.asList(defines));
    }
}
