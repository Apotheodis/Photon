package at.redi2go.photonics.client.render.vulkan;

import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.KHRPushDescriptor;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

/**
 * A compute pipeline over storage buffers at set 0, bindings 0..n-1. It uses
 * push descriptors, which Minecraft's Vulkan backend already requires.
 */
public final class VulkanComputePipeline implements AutoCloseable {
    private final VulkanDevice device;
    private final String name;
    private final int bufferCount;
    private long shaderModule;
    private long setLayout;
    private long pipelineLayout;
    private long pipeline;

    public VulkanComputePipeline(String name, String glsl, int bufferCount) {
        this.device = VulkanContext.device();
        this.name = name;
        this.bufferCount = bufferCount;
        ByteBuffer spirv = compile(name, glsl);
        try {
            create(spirv);
        } catch (RuntimeException | Error failure) {
            destroy(shaderModule, setLayout, pipelineLayout, pipeline);
            throw failure;
        } finally {
            MemoryUtil.memFree(spirv);
        }
    }

    /** Records a dispatch with full memory barriers on both sides. */
    public void dispatch(int groupsX, int groupsY, int groupsZ, VulkanGpuBuffer... buffers) {
        if (pipeline == 0L) throw new IllegalStateException("Compute pipeline " + name + " is closed");
        if (buffers.length != bufferCount) {
            throw new IllegalArgumentException(name + " needs " + bufferCount + " buffers, got " + buffers.length);
        }

        var commands = VulkanContext.commandBuffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var writes = VkWriteDescriptorSet.calloc(bufferCount, stack);
            for (int i = 0; i < bufferCount; i++) {
                var info = VkDescriptorBufferInfo.calloc(1, stack);
                info.get(0).buffer(buffers[i].vkBuffer()).offset(0L).range(VK12.VK_WHOLE_SIZE);
                writes.get(i).sType$Default()
                    .dstBinding(i)
                    .descriptorCount(1)
                    .descriptorType(VK12.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(info);
            }

            VulkanCommandEncoder.memoryBarrier(commands, stack);
            VK12.vkCmdBindPipeline(commands, VK12.VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            KHRPushDescriptor.vkCmdPushDescriptorSetKHR(
                commands, VK12.VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, writes
            );
            VK12.vkCmdDispatch(commands, groupsX, groupsY, groupsZ);
            VulkanCommandEncoder.memoryBarrier(commands, stack);
        }
    }

    private void create(ByteBuffer spirv) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var handle = stack.callocLong(1);
            check(VK12.vkCreateShaderModule(
                device.vkDevice(),
                VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spirv),
                null,
                handle
            ), "shader module");
            shaderModule = handle.get(0);

            var bindings = VkDescriptorSetLayoutBinding.calloc(bufferCount, stack);
            for (int i = 0; i < bufferCount; i++) {
                bindings.get(i).binding(i)
                    .descriptorType(VK12.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .descriptorCount(1)
                    .stageFlags(VK12.VK_SHADER_STAGE_COMPUTE_BIT);
            }
            check(VK12.vkCreateDescriptorSetLayout(
                device.vkDevice(),
                VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .flags(KHRPushDescriptor.VK_DESCRIPTOR_SET_LAYOUT_CREATE_PUSH_DESCRIPTOR_BIT_KHR)
                    .pBindings(bindings),
                null,
                handle
            ), "descriptor set layout");
            setLayout = handle.get(0);

            check(VK12.vkCreatePipelineLayout(
                device.vkDevice(),
                VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pSetLayouts(stack.longs(setLayout)),
                null,
                handle
            ), "pipeline layout");
            pipelineLayout = handle.get(0);

            var stage = VkPipelineShaderStageCreateInfo.calloc(stack).sType$Default()
                .stage(VK12.VK_SHADER_STAGE_COMPUTE_BIT)
                .module(shaderModule)
                .pName(stack.UTF8("main"));
            var info = VkComputePipelineCreateInfo.calloc(1, stack);
            info.get(0).sType$Default().stage(stage).layout(pipelineLayout);
            check(VK12.vkCreateComputePipelines(device.vkDevice(), 0L, info, null, handle), "compute pipeline");
            pipeline = handle.get(0);
        }
    }

    private void check(int result, String what) {
        VulkanUtils.crashIfFailure(device, result, "Failed to create " + what + " for " + name);
    }

    private static ByteBuffer compile(String name, String glsl) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        long result = 0L;
        ByteBuffer source = MemoryUtil.memUTF8(glsl, false);
        ByteBuffer file = MemoryUtil.memUTF8(name);
        ByteBuffer entry = MemoryUtil.memUTF8("main");
        try {
            Shaderc.shaderc_compile_options_set_target_env(
                options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2
            );
            Shaderc.shaderc_compile_options_set_optimization_level(
                options, Shaderc.shaderc_optimization_level_performance
            );
            result = Shaderc.shaderc_compile_into_spv(
                compiler, source, Shaderc.shaderc_compute_shader, file, entry, options
            );
            if (Shaderc.shaderc_result_get_compilation_status(result)
                != Shaderc.shaderc_compilation_status_success) {
                throw new IllegalStateException(
                    "Could not compile " + name + ": " + Shaderc.shaderc_result_get_error_message(result)
                );
            }
            ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
            ByteBuffer copy = MemoryUtil.memAlloc(bytes.remaining());
            MemoryUtil.memCopy(bytes, copy);
            return copy;
        } finally {
            if (result != 0L) Shaderc.shaderc_result_release(result);
            MemoryUtil.memFree(entry);
            MemoryUtil.memFree(file);
            MemoryUtil.memFree(source);
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    @Override
    public void close() {
        if (pipeline == 0L) return;
        long module = shaderModule;
        long set = setLayout;
        long layout = pipelineLayout;
        long handle = pipeline;
        pipeline = 0L;
        VulkanContext.destroyLater(() -> destroy(module, set, layout, handle));
    }

    private void destroy(long module, long set, long layout, long handle) {
        VK12.vkDestroyPipeline(device.vkDevice(), handle, null);
        VK12.vkDestroyPipelineLayout(device.vkDevice(), layout, null);
        VK12.vkDestroyDescriptorSetLayout(device.vkDevice(), set, null);
        VK12.vkDestroyShaderModule(device.vkDevice(), module, null);
    }
}
