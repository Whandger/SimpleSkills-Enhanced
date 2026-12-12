package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Hardware depth-mask occlusion renderer for {@link RefractorBlock}.
 *
 * <p>During chunk section compilation, exposed Refractor faces are greedy-merged per face direction
 * into lightweight {@code POSITION}-only quad arrays (separating solid placeable Refractor blocks from
 * the open-top Sanctuary veil). On each frame, right after the sky pass and strictly before opaque
 * terrain, entities, block entities, particles, classic translucency, and OIT, this pass binds
 * {@link RenderPipelines#WATER_MASK} ({@code writeMask = 0, writeDepth = true, cull = true,
 * depthTest = >=}) so every pixel behind a Refractor face is rejected by the hardware depth test
 * while the color buffer remains untouched sky.
 */
public final class RefractorOcclusionRenderer {
    private static final int GPU_VERTEX_USAGE = 32; // GpuBuffer.USAGE_VERTEX (matches SkyRenderer/CubeMap)

    private static final Map<Long, SectionMeshData> SECTIONS = new ConcurrentHashMap<>();
    private static final List<DrawItem> FRAME_DRAWS = new ArrayList<>(128);
    private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
    private static final Vector3f ZERO_OFFSET = new Vector3f();
    private static final Matrix4f IDENTITY_TEX = new Matrix4f();
    private static final Set<Long> SCANNED_CHUNKS = ConcurrentHashMap.newKeySet();

    private static GpuBufferSlice @Nullable [] frameTransformSlices;
    private static volatile boolean needsLoadedChunkRescan = true;
    private static int sweepTick;
    private static boolean loggedFirstCompile;

    // Dynamically derived bounding volume of all currently loaded VEIL blocks (zero world-seed dependency)
    private static volatile boolean hasVeilBounds;
    private static volatile double veilMinX, veilMaxX, veilMinY, veilMaxY, veilMinZ, veilMaxZ;
    private static volatile boolean cameraInsideVeil;
    private static volatile boolean boundsDirty = true;

    private RefractorOcclusionRenderer() {}

    private static final class SectionMeshData {
        final int originX;
        final int originY;
        final int originZ;
        final AABB bounds;
        final float @Nullable [] solidQuads;
        final float @Nullable [] veilQuads;
        final boolean hasVeil;
        final int veilLocalMinX, veilLocalMaxX, veilLocalMinY, veilLocalMaxY, veilLocalMinZ, veilLocalMaxZ;

        // Render-thread owned GPU resources
        @Nullable GpuBuffer solidBuffer;
        int solidQuadCount;
        @Nullable GpuBuffer veilBuffer;
        int veilQuadCount;
        boolean uploaded;

        SectionMeshData(int originX, int originY, int originZ,
                        float @Nullable [] solidQuads, float @Nullable [] veilQuads,
                        boolean hasVeil, int vMinX, int vMaxX, int vMinY, int vMaxY, int vMinZ, int vMaxZ) {
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.bounds = new AABB(originX, originY, originZ, originX + 16, originY + 16, originZ + 16);
            this.solidQuads = solidQuads;
            this.veilQuads = veilQuads;
            this.hasVeil = hasVeil;
            this.veilLocalMinX = vMinX;
            this.veilLocalMaxX = vMaxX;
            this.veilLocalMinY = vMinY;
            this.veilLocalMaxY = vMaxY;
            this.veilLocalMinZ = vMinZ;
            this.veilLocalMaxZ = vMaxZ;
        }

        void ensureUploaded() {
            if (uploaded) return;
            uploaded = true;
            if (solidQuads != null && solidQuads.length >= 12) {
                solidQuadCount = solidQuads.length / 12;
                solidBuffer = uploadQuadBuffer("Refractor solid mask", solidQuads);
            }
            if (veilQuads != null && veilQuads.length >= 12) {
                veilQuadCount = veilQuads.length / 12;
                veilBuffer = uploadQuadBuffer("Refractor veil mask", veilQuads);
            }
        }

        void close() {
            if (solidBuffer != null) {
                solidBuffer.close();
                solidBuffer = null;
            }
            if (veilBuffer != null) {
                veilBuffer.close();
                veilBuffer = null;
            }
            solidQuadCount = 0;
            veilQuadCount = 0;
        }
    }

    private record DrawItem(int originX, int originY, int originZ, GpuBuffer buffer, int quadCount) {}

    // Queue of stale GPU buffers retired by background section rebuilds to be closed on render thread
    private static final java.util.concurrent.ConcurrentLinkedQueue<SectionMeshData> RETIRED =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    // Sections marked dirty via ClientLevel.setBlocksDirty (ensures live updates under Sodium as well as vanilla)
    private static final java.util.Set<Long> DIRTY_SECTIONS = ConcurrentHashMap.newKeySet();

    /**
     * Scans a newly loaded client chunk for any sections whose block-state palette contains a
     * {@link RefractorBlock}. Necessary when Sodium replaces vanilla {@code SectionCompiler.compile}.
     */
    public static void onChunkLoad(ClientLevel level, LevelChunk chunk) {
        if (level == null || chunk == null) return;
        LevelChunkSection[] sections = chunk.getSections();
        int minSectionY = chunk.getMinSectionY();
        int cx = chunk.getPos().x();
        int cz = chunk.getPos().z();
        SCANNED_CHUNKS.add(ChunkPos.pack(cx, cz));
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection sec = sections[i];
            if (sec == null || sec.hasOnlyAir()) continue;
            if (sec.maybeHas(state -> state.getBlock() instanceof RefractorBlock)) {
                compileSection(SectionPos.of(cx, minSectionY + i, cz), level);
                if (!loggedFirstCompile) {
                    loggedFirstCompile = true;
                    Simpleskills.LOGGER.info("Compiled Refractor depth-occlusion section at chunk [{}, {}, {}].", cx, minSectionY + i, cz);
                }
            }
        }
    }

    /** Marks all loaded chunks for an incremental rescan (e.g., after renderer reload or Sodium init). */
    public static void requestLoadedChunkRescan() {
        needsLoadedChunkRescan = true;
        SCANNED_CHUNKS.clear();
    }

    private static void scanLoadedChunksAroundCamera(ClientLevel level, Vec3 camPos) {
        int centerCX = SectionPos.blockToSectionCoord(camPos.x);
        int centerCZ = SectionPos.blockToSectionCoord(camPos.z);
        int radius = Math.min(20, Minecraft.getInstance().options.getEffectiveRenderDistance() + 1);
        for (int cx = centerCX - radius; cx <= centerCX + radius; cx++) {
            for (int cz = centerCZ - radius; cz <= centerCZ + radius; cz++) {
                long chunkKey = ChunkPos.pack(cx, cz);
                if (SCANNED_CHUNKS.contains(chunkKey)) continue;
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk != null) {
                    onChunkLoad(level, chunk);
                }
            }
        }
        needsLoadedChunkRescan = false;
    }

    /** Queues a section rebuild when a RefractorBlock (or a block adjacent to one) changes on the client. */
    public static void onBlockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
        boolean refractorTouched = oldState.getBlock() instanceof RefractorBlock
                || newState.getBlock() instanceof RefractorBlock;
        int sx = SectionPos.blockToSectionCoord(pos.getX());
        int sy = SectionPos.blockToSectionCoord(pos.getY());
        int sz = SectionPos.blockToSectionCoord(pos.getZ());
        long key = SectionPos.asLong(sx, sy, sz);
        if (refractorTouched || SECTIONS.containsKey(key)) {
            DIRTY_SECTIONS.add(key);
            int lx = pos.getX() & 15;
            int ly = pos.getY() & 15;
            int lz = pos.getZ() & 15;
            if (lx == 0) DIRTY_SECTIONS.add(SectionPos.asLong(sx - 1, sy, sz));
            else if (lx == 15) DIRTY_SECTIONS.add(SectionPos.asLong(sx + 1, sy, sz));
            if (ly == 0) DIRTY_SECTIONS.add(SectionPos.asLong(sx, sy - 1, sz));
            else if (ly == 15) DIRTY_SECTIONS.add(SectionPos.asLong(sx, sy + 1, sz));
            if (lz == 0) DIRTY_SECTIONS.add(SectionPos.asLong(sx, sy, sz - 1));
            else if (lz == 15) DIRTY_SECTIONS.add(SectionPos.asLong(sx, sy, sz + 1));
        }
    }

    /**
     * Called from {@link com.github.ob_yekt.simpleskills.mixin.SectionCompilerMixin} on worker or render threads,
     * or from chunk-load / dirty-section hooks when Sodium is active.
     * Greedy-merges all exposed solid and veil Refractor faces inside this 16x16x16 section.
     */
    public static void compileSection(SectionPos sectionPos, BlockGetter region) {
        int ox = sectionPos.minBlockX();
        int oy = sectionPos.minBlockY();
        int oz = sectionPos.minBlockZ();

        // Fast pass: check if this section contains any RefractorBlock at all
        byte[] modes = null;
        boolean hasVeil = false;
        int vMinX = 16, vMaxX = -1, vMinY = 16, vMaxY = -1, vMinZ = 16, vMaxZ = -1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int ly = 0; ly < 16; ly++) {
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    pos.set(ox + lx, oy + ly, oz + lz);
                    BlockState state = region.getBlockState(pos);
                    if (state.getBlock() instanceof RefractorBlock) {
                        if (modes == null) modes = new byte[4096];
                        int mode = state.getValue(RefractorBlock.OCCLUDE_MODE);
                        modes[(ly << 8) | (lz << 4) | lx] = (byte) (mode + 1); // +1 so 0 means non-refractor
                        if (mode != RefractorBlock.MODE_SOLID) {
                            hasVeil = true;
                            if (lx < vMinX) vMinX = lx;
                            if (lx > vMaxX) vMaxX = lx;
                            if (ly < vMinY) vMinY = ly;
                            if (ly > vMaxY) vMaxY = ly;
                            if (lz < vMinZ) vMinZ = lz;
                            if (lz > vMaxZ) vMaxZ = lz;
                        }
                    }
                }
            }
        }

        long sectionKey = sectionPos.asLong();
        if (modes == null) {
            SectionMeshData old = SECTIONS.remove(sectionKey);
            if (old != null) {
                RETIRED.add(old);
                if (old.hasVeil) boundsDirty = true;
            }
            return;
        }

        FloatArrayList solidQuads = new FloatArrayList();
        FloatArrayList veilQuads = new FloatArrayList();
        greedyBuildFaces(modes, ox, oy, oz, region, false, solidQuads);
        if (hasVeil) {
            greedyBuildFaces(modes, ox, oy, oz, region, true, veilQuads);
        }

        float[] solidArr = solidQuads.isEmpty() ? null : solidQuads.toFloatArray();
        float[] veilArr = veilQuads.isEmpty() ? null : veilQuads.toFloatArray();

        if (solidArr == null && veilArr == null && !hasVeil) {
            SectionMeshData old = SECTIONS.remove(sectionKey);
            if (old != null) {
                RETIRED.add(old);
                if (old.hasVeil) boundsDirty = true;
            }
            return;
        }

        SectionMeshData next = new SectionMeshData(
                ox, oy, oz, solidArr, veilArr, hasVeil,
                vMinX, vMaxX, vMinY, vMaxY, vMinZ, vMaxZ);
        SectionMeshData old = SECTIONS.put(sectionKey, next);
        if (old != null) RETIRED.add(old);
        if (hasVeil || (old != null && old.hasVeil)) {
            boundsDirty = true;
        }
    }

    /** 2D greedy mesher across all 6 face directions for either solid (veil=false) or veil (veil=true) blocks. */
    private static void greedyBuildFaces(byte[] modes, int ox, int oy, int oz,
                                         BlockGetter region, boolean veilPass,
                                         FloatArrayList out) {
        boolean[] mask = new boolean[256];
        BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();

        for (Direction dir : Direction.values()) {
            if (veilPass && dir == Direction.UP) continue;
            int stepX = dir.getStepX();
            int stepY = dir.getStepY();
            int stepZ = dir.getStepZ();

            for (int slice = 0; slice < 16; slice++) {
                boolean anyInSlice = false;
                for (int v = 0; v < 16; v++) {
                    for (int u = 0; u < 16; u++) {
                        int lx, ly, lz;
                        switch (dir.getAxis()) {
                            case Y -> { lx = u; ly = slice; lz = v; }
                            case Z -> { lx = u; ly = v; lz = slice; }
                            default -> { lx = slice; ly = v; lz = u; } // X
                        }
                        int encoded = modes[(ly << 8) | (lz << 4) | lx];
                        boolean emit = false;
                        if (encoded > 0) {
                            int mode = encoded - 1;
                            boolean isVeil = mode != RefractorBlock.MODE_SOLID;
                            if (isVeil == veilPass && (!veilPass || RefractorBlock.emitsVeilFace(mode, dir))) {
                                int nx = lx + stepX;
                                int ny = ly + stepY;
                                int nz = lz + stepZ;
                                boolean neighborBlocksFace;
                                if (nx >= 0 && nx < 16 && ny >= 0 && ny < 16 && nz >= 0 && nz < 16
                                        && modes[(ny << 8) | (nz << 4) | nx] > 0) {
                                    int nMode = modes[(ny << 8) | (nz << 4) | nx] - 1;
                                    // Cull internal seams between same-kind Refractor blocks
                                    neighborBlocksFace = (nMode != RefractorBlock.MODE_SOLID) == veilPass;
                                } else {
                                    neighborPos.set(ox + nx, oy + ny, oz + nz);
                                    BlockState nState = region.getBlockState(neighborPos);
                                    if (nState.getBlock() instanceof RefractorBlock) {
                                        neighborBlocksFace = RefractorBlock.isVeil(nState) == veilPass;
                                    } else {
                                        neighborBlocksFace = !veilPass && nState.isSolidRender();
                                    }
                                }
                                emit = !neighborBlocksFace;
                            }
                        }
                        mask[(v << 4) | u] = emit;
                        anyInSlice |= emit;
                    }
                }
                if (!anyInSlice) continue;

                // Greedy rectangle merge over the 16x16 slice
                for (int v = 0; v < 16; v++) {
                    for (int u = 0; u < 16; ) {
                        int idx = (v << 4) | u;
                        if (!mask[idx]) {
                            u++;
                            continue;
                        }
                        int w = 1;
                        while (u + w < 16 && mask[idx + w]) w++;
                        int h = 1;
                        outer:
                        while (v + h < 16) {
                            int row = ((v + h) << 4) | u;
                            for (int k = 0; k < w; k++) {
                                if (!mask[row + k]) break outer;
                            }
                            h++;
                        }
                        for (int dv = 0; dv < h; dv++) {
                            int row = ((v + dv) << 4) | u;
                            for (int du = 0; du < w; du++) {
                                mask[row + du] = false;
                            }
                        }
                        emitGreedyQuad(out, dir, slice, u, v, w, h);
                        u += w;
                    }
                }
            }
        }
    }

    /** Emits one CCW-wound quad whose outward normal matches {@code dir}. */
    private static void emitGreedyQuad(FloatArrayList out, Direction dir,
                                       int slice, int u, int v, int w, int h) {
        switch (dir) {
            case DOWN -> { // y = slice, x in [u..u+w], z in [v..v+h]
                float x0 = u, x1 = u + w, y = slice, z0 = v, z1 = v + h;
                putQuad(out, x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1);
            }
            case UP -> { // y = slice + 1, x in [u..u+w], z in [v..v+h]
                float x0 = u, x1 = u + w, y = slice + 1, z0 = v, z1 = v + h;
                putQuad(out, x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0);
            }
            case NORTH -> { // z = slice, x in [u..u+w], y in [v..v+h]
                float x0 = u, x1 = u + w, y0 = v, y1 = v + h, z = slice;
                putQuad(out, x0, y0, z, x0, y1, z, x1, y1, z, x1, y0, z);
            }
            case SOUTH -> { // z = slice + 1, x in [u..u+w], y in [v..v+h]
                float x0 = u, x1 = u + w, y0 = v, y1 = v + h, z = slice + 1;
                putQuad(out, x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z);
            }
            case WEST -> { // x = slice, z in [u..u+w], y in [v..v+h]
                float x = slice, y0 = v, y1 = v + h, z0 = u, z1 = u + w;
                putQuad(out, x, y0, z0, x, y0, z1, x, y1, z1, x, y1, z0);
            }
            case EAST -> { // x = slice + 1, z in [u..u+w], y in [v..v+h]
                float x = slice + 1, y0 = v, y1 = v + h, z0 = u, z1 = u + w;
                putQuad(out, x, y0, z0, x, y1, z0, x, y1, z1, x, y0, z1);
            }
        }
    }

    private static void putQuad(FloatArrayList out,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3) {
        out.add(x0); out.add(y0); out.add(z0);
        out.add(x1); out.add(y1); out.add(z1);
        out.add(x2); out.add(y2); out.add(z2);
        out.add(x3); out.add(y3); out.add(z3);
    }

    @Nullable
    private static GpuBuffer uploadQuadBuffer(String label, float[] quads) {
        int vertexCount = quads.length / 3;
        int byteSize = vertexCount * DefaultVertexFormat.POSITION.getVertexSize();
        try (ByteBufferBuilder allocator = ByteBufferBuilder.exactlySized(byteSize)) {
            BufferBuilder builder = new BufferBuilder(allocator, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION);
            for (int i = 0; i < quads.length; i += 3) {
                builder.addVertex(quads[i], quads[i + 1], quads[i + 2]);
            }
            try (MeshData meshData = builder.buildOrThrow()) {
                return RenderSystem.getDevice().createBuffer(() -> label, GPU_VERTEX_USAGE, meshData.vertexBuffer());
            }
        }
    }

    /** Called on the render thread BEFORE opening the main RenderPass (inside prepareTranslucents). */
    public static void prepareFrame(CameraRenderState camera) {
        drainRetired();
        ClientLevel level = Minecraft.getInstance().level;
        Vec3 camPos = camera.pos;
        if (level != null) {
            if (!DIRTY_SECTIONS.isEmpty()) {
                Iterator<Long> it = DIRTY_SECTIONS.iterator();
                while (it.hasNext()) {
                    long key = it.next();
                    it.remove();
                    compileSection(SectionPos.of(key), level);
                }
            }
            if (needsLoadedChunkRescan || (++sweepTick % 20 == 0)) {
                scanLoadedChunksAroundCamera(level, camPos);
            }
        } else {
            DIRTY_SECTIONS.clear();
        }
        FRAME_DRAWS.clear();
        frameTransformSlices = null;
        if (SECTIONS.isEmpty()) {
            hasVeilBounds = false;
            cameraInsideVeil = false;
            AetherialVisibilityState.setRevealed(true);
            return;
        }

        if (boundsDirty) {
            recomputeVeilBounds();
        }

        boolean insideVeil = isPointInsideVeilInterior(camPos.x, camPos.y, camPos.z);
        cameraInsideVeil = insideVeil;
        AetherialVisibilityState.setRevealed(insideVeil || !hasVeilBounds || camPos.y > veilMaxY - 4.0);

        int maxQuads = 0;
        double maxDist = (Minecraft.getInstance().options.getEffectiveRenderDistance() + 3) * 16.0;
        double maxDistSq = maxDist * maxDist;

        for (SectionMeshData data : SECTIONS.values()) {
            data.ensureUploaded();
            if (data.solidBuffer == null && (insideVeil || data.veilBuffer == null)) continue;
            double dx = (data.originX + 8.0) - camPos.x;
            double dz = (data.originZ + 8.0) - camPos.z;
            if (dx * dx + dz * dz > maxDistSq) continue;

            if (data.solidBuffer != null && data.solidQuadCount > 0) {
                FRAME_DRAWS.add(new DrawItem(data.originX, data.originY, data.originZ, data.solidBuffer, data.solidQuadCount));
                if (data.solidQuadCount > maxQuads) maxQuads = data.solidQuadCount;
            }
            if (!insideVeil && data.veilBuffer != null && data.veilQuadCount > 0) {
                FRAME_DRAWS.add(new DrawItem(data.originX, data.originY, data.originZ, data.veilBuffer, data.veilQuadCount));
                if (data.veilQuadCount > maxQuads) maxQuads = data.veilQuadCount;
            }
        }

        if (!FRAME_DRAWS.isEmpty()) {
            DynamicGpuData.Transform[] transforms = new DynamicGpuData.Transform[FRAME_DRAWS.size()];
            Matrix4f baseView = new Matrix4f(camera.viewRotationMatrix);
            for (int i = 0; i < FRAME_DRAWS.size(); i++) {
                DrawItem draw = FRAME_DRAWS.get(i);
                Matrix4f mv = new Matrix4f(baseView).translate(
                        (float) (draw.originX() - camPos.x),
                        (float) (draw.originY() - camPos.y),
                        (float) (draw.originZ() - camPos.z));
                transforms[i] = new DynamicGpuData.Transform(mv, WHITE, ZERO_OFFSET, IDENTITY_TEX);
            }
            frameTransformSlices = RenderSystem.getDynamicUniforms().writeTransforms(transforms);
        }

        if (maxQuads > 0) {
            RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(maxQuads * 6);
        }
    }

    /**
     * Executes the depth-only Refractor pre-pass inside the main solid RenderPass,
     * immediately AFTER sky rendering and BEFORE opaque terrain, entities, block entities,
     * particles, classic translucency, and OIT.
     */
    public static void renderDepthMask(RenderPass renderPass, CameraRenderState camera) {
        if (FRAME_DRAWS.isEmpty() || frameTransformSlices == null
                || frameTransformSlices.length < FRAME_DRAWS.size()) {
            return;
        }

        renderPass.pushDebugGroup(() -> "Refractor Depth Occlusion Mask");
        CompiledRenderPipeline pipeline = RenderSystem.getCompiledPipeline(RenderPipelines.WATER_MASK);
        RenderSystem.AutoStorageIndexBuffer autoIndices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        GpuBuffer indexBuffer = autoIndices.getBuffer();
        var indexType = autoIndices.type();

        renderPass.setPipeline(pipeline);
        renderPass.setIndexBuffer(indexBuffer, indexType);

        for (int i = 0; i < FRAME_DRAWS.size(); i++) {
            DrawItem draw = FRAME_DRAWS.get(i);
            renderPass.setUniform("DynamicTransforms", frameTransformSlices[i]);
            renderPass.setVertexBuffer(0, draw.buffer().slice());
            renderPass.drawIndexed(draw.quadCount() * 6, 1, 0, 0, 0);
        }
        renderPass.popDebugGroup();
    }

    /**
     * Checks whether a point (such as a glowing entity or see-through nametag) lies behind a Refractor
     * occluder relative to the active camera, preventing depth-ignoring overlays from leaking through.
     */
    public static boolean isOverlayOccluded(ClientLevel level, Vec3 camPos, double tx, double ty, double tz) {
        if (SECTIONS.isEmpty()) return false;
        // 1. Fast Sanctuary veil enclosure check: camera outside & below crown, target inside
        if (hasVeilBounds && !cameraInsideVeil && camPos.y <= veilMaxY
                && isPointInsideVeilInterior(tx, ty, tz)) {
            return true;
        }
        // 2. General ray check for player-placed solid Refractor blocks (only called for glowing/named entities!)
        double dx = tx - camPos.x;
        double dy = ty - camPos.y;
        double dz = tz - camPos.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0 || dist > 160.0) return false;
        int steps = Math.min(128, (int) Math.ceil(dist * 1.5));
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            probe.set(
                    Math.floor(camPos.x + dx * t),
                    Math.floor(camPos.y + dy * t),
                    Math.floor(camPos.z + dz * t));
            BlockState state = level.getBlockState(probe);
            if (state.getBlock() instanceof RefractorBlock) {
                if (!RefractorBlock.isVeil(state) || !cameraInsideVeil) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Hides selection wireframe on RefractorBlock unless the player is actively holding a Refractor Block. */
    public static boolean shouldSuppressBlockOutline(ClientLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof RefractorBlock)) return false;
        if (RefractorBlock.isVeil(state)) return true;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return true;
        return !client.player.getMainHandItem().is(AetherialContent.REFRACTOR_BLOCK_ITEM)
                && !client.player.getOffhandItem().is(AetherialContent.REFRACTOR_BLOCK_ITEM);
    }

    public static void onChunkUnload(int chunkX, int chunkZ) {
        SCANNED_CHUNKS.remove(ChunkPos.pack(chunkX, chunkZ));
        boolean removedVeil = false;
        Iterator<Map.Entry<Long, SectionMeshData>> it = SECTIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, SectionMeshData> entry = it.next();
            long key = entry.getKey();
            if (SectionPos.x(key) == chunkX && SectionPos.z(key) == chunkZ) {
                SectionMeshData data = entry.getValue();
                it.remove();
                RETIRED.add(data);
                if (data.hasVeil) removedVeil = true;
            }
        }
        if (removedVeil) boundsDirty = true;
    }

    public static void clear() {
        FRAME_DRAWS.clear();
        frameTransformSlices = null;
        DIRTY_SECTIONS.clear();
        SCANNED_CHUNKS.clear();
        needsLoadedChunkRescan = true;
        for (SectionMeshData data : SECTIONS.values()) {
            data.close();
        }
        SECTIONS.clear();
        drainRetired();
        hasVeilBounds = false;
        cameraInsideVeil = false;
        boundsDirty = false;
        AetherialVisibilityState.setRevealed(true);
    }

    private static void drainRetired() {
        SectionMeshData dead;
        while ((dead = RETIRED.poll()) != null) {
            dead.close();
        }
    }

    private static void recomputeVeilBounds() {
        boundsDirty = false;
        double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        boolean found = false;

        for (SectionMeshData data : SECTIONS.values()) {
            if (!data.hasVeil) continue;
            found = true;
            minX = Math.min(minX, data.originX + data.veilLocalMinX);
            maxX = Math.max(maxX, data.originX + data.veilLocalMaxX + 1);
            minY = Math.min(minY, data.originY + data.veilLocalMinY);
            maxY = Math.max(maxY, data.originY + data.veilLocalMaxY + 1);
            minZ = Math.min(minZ, data.originZ + data.veilLocalMinZ);
            maxZ = Math.max(maxZ, data.originZ + data.veilLocalMaxZ + 1);
        }

        hasVeilBounds = found;
        if (found) {
            veilMinX = minX;
            veilMaxX = maxX;
            veilMinY = minY;
            veilMaxY = maxY;
            veilMinZ = minZ;
            veilMaxZ = maxZ;
        }
    }

    private static boolean isPointInsideVeilInterior(double x, double y, double z) {
        if (!hasVeilBounds) return false;
        if ((veilMaxX - veilMinX) < 24.0 || (veilMaxZ - veilMinZ) < 24.0) return false;
        if (y < veilMinY + 0.75 || y > veilMaxY + 4.0) return false;
        double rx = Math.max(4.0, (veilMaxX - veilMinX) * 0.5 - 1.5);
        double rz = Math.max(4.0, (veilMaxZ - veilMinZ) * 0.5 - 1.5);
        double cx = (veilMinX + veilMaxX) * 0.5;
        double cz = (veilMinZ + veilMaxZ) * 0.5;
        double nx = (x - cx) / rx;
        double nz = (z - cz) / rz;
        return nx * nx + nz * nz <= 1.0;
    }
}
