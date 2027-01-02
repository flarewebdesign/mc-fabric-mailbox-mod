package com.flarewebdesign.overworldpost;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import eu.pb4.polymer.virtualentity.api.elements.BlockDisplayElement;
import eu.pb4.polymer.virtualentity.api.elements.GenericEntityElement;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Set;
import java.util.UUID;

/** Display model of one placed mailbox. Each viewer sees their own flag. */
final class Mailbox {
    // Keep Geyser types out of the model's fields so Java-only servers can inspect it.
    interface BedrockModels {
        boolean render(ServerPlayer viewer);

        void track(UUID id, boolean raised, boolean standing);

        void forget(UUID id);
    }

    // Model units are sixteenths of a block. The roof lip ends at x=9.
    private static final float ARM_X = 10.5f;

    private final ElementHolder model = new ElementHolder();
    private final float angle;
    private final float base;
    private final BlockDisplayElement lowPole, lowFlag, highPole, highFlag;
    private final BedrockModels bridge;
    private final GenericEntityElement bedrockDown, bedrockUp;
    private Set<UUID> unread;

    Mailbox(BlockEntity entity, BedrockModels bridge) {
        this.bridge = bridge;
        var state = entity.getBlockState();
        boolean standing = entity instanceof SignBlockEntity;
        base = standing ? 6 : 0;
        if (standing) {
            angle = (float) (-state.getValue(StandingSignBlock.ROTATION) * Math.PI / 8);
            // Cover the sign stem without changing the anchor or the height of the box.
            part(Blocks.STRIPPED_SPRUCE_WOOD, -3, -6, -3, 6, 6, 6);
            // Overlap the solid block by 1/8 of a model pixel to hide coplanar faces.
            part(Blocks.STRIPPED_SPRUCE_WOOD, -8.125f, 0, -8.125f, 16.25f, 13, 16.125f);
        } else {
            var front = state.getValue(BarrelBlock.FACING);
            angle = front.getAxis().isHorizontal() ? (float) Math.toRadians(-front.toYRot()) : 0;
        }
        part(block("waxed_oxidized_cut_copper"), -9, 13, -9, 18, 3.125f, 18);
        part(Blocks.STRIPPED_SPRUCE_WOOD, -8, 0, 8, 16, 13, 0.25f);
        part(Blocks.STRIPPED_OAK_WOOD, -7, 1, 8.25f, 14, 11, 0.25f);
        part(Blocks.GOLD_BLOCK, -6, 7, 8.5f, 12, 4, 0.5f);
        part(block("black_concrete"), -5.5f, 7.5f, 9, 11, 3, 0.25f);
        part(block("white_concrete"), -4, 5, 9.25f, 8, 4, 0.25f);
        envelopeFold(-1);
        envelopeFold(1);
        part(block("red_concrete"), -1, 6, 9.5f, 2, 1, 0.25f);
        part(Blocks.GOLD_BLOCK, 8, 5.5f, 4, ARM_X - 8, 2.5f, 2.5f);
        lowPole = part(block("red_concrete"), ARM_X, 6, -4, 1, 1.5f, 10);
        lowFlag = part(block("red_concrete"), ARM_X, 2.5f, -4, 1, 3.5f, 4);
        highPole = part(block("red_concrete"), ARM_X, 6, 4.5f, 1, 10, 1.5f);
        highFlag = part(block("red_concrete"), ARM_X, 13.5f, 0, 1, 3.5f, 4.5f);
        bedrockDown = bridge != null ? bedrockModel(false) : null;
        bedrockUp = bridge != null ? bedrockModel(true) : null;
        update(Set.of());
        part(Blocks.GOLD_BLOCK, ARM_X + 1, 5.5f, 4, 1, 2.5f, 2.5f);
    }

    // A block entity can load inside its chunk's completion task. Never block on that same chunk.
    void attach(BlockEntity entity) {
        var pos = entity.getBlockPos();
        var level = (ServerLevel) entity.getLevel();
        if (!attached()) {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return;
            new ChunkAttachment(model, chunk, Vec3.atBottomCenterOf(pos), false);
        }
        // Older saves contain just the marked sign. Retry once clear if a player was in the way.
        if (entity instanceof SignBlockEntity) MailboxTop.placeIfClear(level, pos.above());
    }

    private GenericEntityElement bedrockModel(boolean raised) {
        // Only the Geyser connection receives this carrier. Java keeps the individual displays.
        var carrier =
                new GenericEntityElement() {
                    @Override
                    protected EntityType<?> getEntityType() {
                        return EntityTypes.ARMOR_STAND;
                    }
                };
        // Sample light outside the opaque barrel. Its Bedrock geometry shifts down a block.
        boolean standing = base > 0;
        carrier.setOffset(new Vec3(0, standing ? base / 16 : 1, 0));
        carrier.setYaw((float) Math.toDegrees(-angle));
        bridge.track(carrier.getUuid(), raised, standing);
        return model.addElement(carrier);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id));
    }

    private void envelopeFold(int side) {
        float dx = -side * 3.375f;
        float dy = -2.25f;
        float length = (float) Math.hypot(dx, dy);
        float width = 0.3125f;
        // A display pivots at its corner. Center the strip on the crease before rotating it.
        float inset = width / (2 * length);
        var strip =
                part(
                        block("light_gray_stained_glass"),
                        side * 3.875f + dy * inset,
                        8.8125f - dx * inset,
                        9.5f,
                        length,
                        width,
                        0.0625f);
        strip.setLeftRotation(new Quaternionf().rotateY(angle).rotateZ((float) Math.atan2(dy, dx)));
    }

    private BlockDisplayElement part(
            Block block, float x, float y, float z, float w, float h, float d) {
        var part = new BlockDisplayElement(block.defaultBlockState());
        // A fence mailbox samples darkness inside its barrel. Move the light probe up
        // and translate the geometry back so it still lines up with the solid block.
        if (base == 0) part.setOffset(new Vec3(0, 1, 0));
        position(part, x, y, z, w, h, d);
        part.setViewRange(0.65f);
        return model.addElement(part);
    }

    private void position(
            BlockDisplayElement part, float x, float y, float z, float w, float h, float d) {
        var translation = new Vector3f(x, y + base, z).div(16).rotateY(angle);
        translation.y -= (float) part.getOffset().y();
        part.setTranslation(translation);
        part.setLeftRotation(new Quaternionf().rotateY(angle));
        part.setScale(new Vector3f(w, h, d).div(16));
    }

    void update(Set<UUID> waiting) {
        if (waiting.equals(unread)) return;
        // Polymer 0.19.1 spawns newly visible parts, but GenericEntityElement.stopWatching
        // sends no removal packet when a predicate hides a part.
        for (var viewer : model.getWatchingPlayers()) {
            UUID id = viewer.getPlayer().getUUID();
            boolean raise = waiting.contains(id);
            if (raise == unread.contains(id)) continue;
            if (usesBedrockModel(viewer.getPlayer())) {
                var oldModel = raise ? bedrockDown : bedrockUp;
                viewer.send(new ClientboundRemoveEntitiesPacket(oldModel.getEntityId()));
            }
            var oldPole = raise ? lowPole : highPole;
            var oldFlag = raise ? lowFlag : highFlag;
            viewer.send(
                    new ClientboundRemoveEntitiesPacket(
                            oldPole.getEntityId(), oldFlag.getEntityId()));
        }
        unread = waiting;
        if (bridge != null) {
            bedrockDown.setVisibilityPredicate(
                    p -> bridge.render(p) && !waiting.contains(p.getUUID()));
            bedrockUp.setVisibilityPredicate(
                    p -> bridge.render(p) && waiting.contains(p.getUUID()));
        }
        lowPole.setVisibilityPredicate(p -> !waiting.contains(p.getUUID()));
        lowFlag.setVisibilityPredicate(lowPole.getVisibilityPredicate());
        highPole.setVisibilityPredicate(p -> waiting.contains(p.getUUID()));
        highFlag.setVisibilityPredicate(highPole.getVisibilityPredicate());
    }

    boolean usesBedrockModel(ServerPlayer viewer) {
        return bridge != null && bridge.render(viewer);
    }

    boolean raised(ServerPlayer player) {
        return highPole.getVisibilityPredicate().test(player);
    }

    boolean attached() {
        return model.getAttachment() != null;
    }

    void destroy() {
        model.destroy();
        if (bridge != null) {
            bridge.forget(bedrockDown.getUuid());
            bridge.forget(bedrockUp.getUuid());
        }
    }
}
