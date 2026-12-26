package com.boatleash.client;

import com.boatleash.BoatLeashMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

@Mod.EventBusSubscriber(modid = BoatLeashMod.MODID, value = Dist.CLIENT)
public final class LeashRenderEvents {

    private LeashRenderEvents() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientLeashState.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        boolean drew = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof Boat boat)) {
                continue;
            }
            Entity holder = ClientLeashState.getHolder(boat);
            if (holder == null || !event.getFrustum().isVisible(boat.getBoundingBoxForCulling().inflate(10.0D))) {
                continue;
            }
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            double x = Mth.lerp((double) partial, boat.xo, boat.getX()) - cam.x;
            double y = Mth.lerp((double) partial, boat.yo, boat.getY()) - cam.y;
            double z = Mth.lerp((double) partial, boat.zo, boat.getZ()) - cam.z;
            poseStack.translate(x, y, z);
            renderLeash(boat, partial, poseStack, bufferSource, holder);
            poseStack.popPose();
            drew = true;
        }
        if (drew) {
            bufferSource.endBatch(RenderType.leash());
        }
    }

    private static void renderLeash(Boat boat, float partialTicks, PoseStack poseStack,
                                    MultiBufferSource buffer, Entity holder) {
        Vec3 holderPos = holder.getRopeHoldPosition(partialTicks);
        double rot = (double) (Mth.lerp(partialTicks, boat.yRotO, boat.getYRot()) * ((float) Math.PI / 180.0F)) + (Math.PI / 2.0D);
        Vec3 offset = boat.getLeashOffset(partialTicks);
        double ox = Math.cos(rot) * offset.z + Math.sin(rot) * offset.x;
        double oz = Math.sin(rot) * offset.z - Math.cos(rot) * offset.x;
        double boatX = Mth.lerp((double) partialTicks, boat.xo, boat.getX()) + ox;
        double boatY = Mth.lerp((double) partialTicks, boat.yo, boat.getY()) + offset.y;
        double boatZ = Mth.lerp((double) partialTicks, boat.zo, boat.getZ()) + oz;
        poseStack.translate(ox, offset.y, oz);
        float dx = (float) (holderPos.x - boatX);
        float dy = (float) (holderPos.y - boatY);
        float dz = (float) (holderPos.z - boatZ);
        VertexConsumer consumer = buffer.getBuffer(RenderType.leash());
        Matrix4f matrix = poseStack.last().pose();
        float normalScale = Mth.invSqrt(dx * dx + dz * dz) * 0.025F / 2.0F;
        float nx = dz * normalScale;
        float nz = dx * normalScale;
        BlockPos boatPos = BlockPos.containing(boat.getEyePosition(partialTicks));
        BlockPos holderBlockPos = BlockPos.containing(holder.getEyePosition(partialTicks));
        int boatBlockLight = boat.level().getBrightness(LightLayer.BLOCK, boatPos);
        int holderBlockLight = boat.level().getBrightness(LightLayer.BLOCK, holderBlockPos);
        int boatSkyLight = boat.level().getBrightness(LightLayer.SKY, boatPos);
        int holderSkyLight = boat.level().getBrightness(LightLayer.SKY, holderBlockPos);

        for (int i = 0; i <= 24; ++i) {
            addVertexPair(consumer, matrix, dx, dy, dz, boatBlockLight, holderBlockLight,
                    boatSkyLight, holderSkyLight, 0.025F, 0.025F, nx, nz, i, false);
        }
        for (int i = 24; i >= 0; --i) {
            addVertexPair(consumer, matrix, dx, dy, dz, boatBlockLight, holderBlockLight,
                    boatSkyLight, holderSkyLight, 0.025F, 0.0F, nx, nz, i, true);
        }
    }

    private static void addVertexPair(VertexConsumer consumer, Matrix4f matrix, float dx, float dy, float dz,
                                      int blockLight, int holderBlockLight, int skyLight, int holderSkyLight,
                                      float yOffset, float thickness, float nx, float nz, int index, boolean reverse) {
        float progress = (float) index / 24.0F;
        int packedBlock = (int) Mth.lerp(progress, (float) blockLight, (float) holderBlockLight);
        int packedSky = (int) Mth.lerp(progress, (float) skyLight, (float) holderSkyLight);
        int light = LightTexture.pack(packedBlock, packedSky);
        float shade = index % 2 == (reverse ? 1 : 0) ? 0.7F : 1.0F;
        float r = 0.5F * shade;
        float g = 0.4F * shade;
        float b = 0.3F * shade;
        float x = dx * progress;
        float y = dy > 0.0F
                ? dy * progress * progress
                : dy - dy * (1.0F - progress) * (1.0F - progress);
        float z = dz * progress;
        consumer.vertex(matrix, x - nx, y + yOffset, z + nz).color(r, g, b, 1.0F).uv2(light).endVertex();
        consumer.vertex(matrix, x + nx, y + thickness - yOffset, z - nz).color(r, g, b, 1.0F).uv2(light).endVertex();
    }
}
