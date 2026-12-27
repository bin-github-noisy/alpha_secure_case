package cn.blockforge.generated.alphasecurecase.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Transparency;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.joml.Vector3f;

/**
 * 把预烘焙的三角/四边网格当成一个物品模型加载：几何来自上传的 Alpha 安全箱 bbmodel，
 * 这里只负责在资源重载时把它构建成 BakedQuad 列表。
 *
 * <p>烘焙时另外留一份<b>低模</b>（{@link LowDetail}）：这些模型动辄两三千、最大的上万面，
 * 玩家自己穿一件没问题，可拾荒者一刷就是几十只、每只身上又都挂着一件，
 * 逐帧提交整份网格能把帧率直接拖垮。低模把面数砍到几百个面，贴图、材质和挂载变换都不变，
 * 于是拾荒者身上的胸挂照样看得出来是哪一件，每帧要多提交的顶点却少了两个数量级。</p>
 *
 * <p>低模几何来自模型 JSON 里的 {@code low} 字段（{@code tools/bake_low_detail.py} 用 QEM 减面在
 * 烘焙阶段算好，保留轮廓与每个面的 UV）：加载时只要照着它建面就行，不用再猜该留哪些面。
 * 附加包或老模型没有这个字段时，才退回 {@link #pickLowDetailQuads} 那套按面积挑面的老办法。</p>
 */
public final class MeshUnbakedModel implements UnbakedModel {
    /**
     * 没有预烘焙低模时，完整面数不超过这个数（约一千来面）就直接画完整网格，
     * 不再挑面；超过才按下面的粗网格规则挑。模组自带模型都在烘焙阶段算好了低模（目标 2000 面），
     * 只有附加包模型会走到这个退路。
     */
    private static final int LOW_DETAIL_QUADS = 1200;
    /** 粗网格里每格最多留几个面（留着厚度方向前后两片都能保住）。 */
    private static final int LOW_DETAIL_PER_CELL = 2;
    /** 最多粗化几次；面够少的模型第一次就能过关。 */
    private static final int LOW_DETAIL_PASSES = 8;
    /** 模型 id -> 模型对象。资源重载时由 ModelLoadingPlugin 重新登记（同名覆盖）。 */
    private static final Map<Identifier, MeshUnbakedModel> BY_MODEL_ID = new ConcurrentHashMap<>();
    /** 物品 -> 它的模型 id。物品注册 id 不会变，这份可以直接一直缓存。 */
    private static final Map<Item, Identifier> MODEL_ID_BY_ITEM = new ConcurrentHashMap<>();

    private final TextureSlots.Data textureSlots;
    private final ItemTransforms transforms;
    private final List<MeshQuad> quads;
    /** 烘焙时预先减好面的低模几何（模型 JSON 的 {@code low} 字段）；没有就是空表。 */
    private final List<MeshQuad> lowQuads;
    private final float minX;
    private final float minY;
    private final float minZ;
    private final float maxX;
    private final float maxY;
    private final float maxZ;
    /** 烘焙时填进来的低模；没烘焙完时是 null。 */
    private volatile LowDetail lowDetail;

    private MeshUnbakedModel(TextureSlots.Data textureSlots, ItemTransforms transforms,
                             List<MeshQuad> quads, List<MeshQuad> lowQuads) {
        this.textureSlots = textureSlots;
        this.transforms = transforms;
        this.quads = quads;
        this.lowQuads = lowQuads;
        float x0 = Float.MAX_VALUE;
        float y0 = Float.MAX_VALUE;
        float z0 = Float.MAX_VALUE;
        float x1 = -Float.MAX_VALUE;
        float y1 = -Float.MAX_VALUE;
        float z1 = -Float.MAX_VALUE;
        for (MeshQuad quad : quads) {
            for (int vertex = 0; vertex < 4; vertex++) {
                float x = quad.positions[vertex * 3];
                float y = quad.positions[vertex * 3 + 1];
                float z = quad.positions[vertex * 3 + 2];
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                z0 = Math.min(z0, z);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
                z1 = Math.max(z1, z);
            }
        }
        this.minX = quads.isEmpty() ? 0.0F : x0;
        this.minY = quads.isEmpty() ? 0.0F : y0;
        this.minZ = quads.isEmpty() ? 0.0F : z0;
        this.maxX = quads.isEmpty() ? 0.0F : x1;
        this.maxY = quads.isEmpty() ? 0.0F : y1;
        this.maxZ = quads.isEmpty() ? 0.0F : z1;
    }

    /**
     * 给拾荒者用的简化模型：面数已经砍到一百多个，材质信息与完整模型一致，
     * 直接用 {@code SubmitNodeCollector#submitItem} 提交即可，不用再逐帧解析物品模型。
     *
     * @param quads 低模的几何
     * @param maxZ  完整模型包围盒最靠前的 z（未居中的原始网格坐标，0..1 方块；居中后的值要减 0.5），
     *              没给贴背锚点时按它把模型贴到后背
     */
    public record LowDetail(ItemQuads quads, float maxZ) {
        public boolean isEmpty() {
            return this.quads.isEmpty();
        }
    }

    public static MeshUnbakedModel fromJson(JsonObject json) {
        JsonObject texturesJson = json.getAsJsonObject("textures");
        TextureSlots.Data slots = texturesJson == null
                ? TextureSlots.Data.EMPTY
                : TextureSlots.parseTextureMap(texturesJson);
        ItemTransforms transforms = parseTransforms(json.getAsJsonObject("display"));

        List<MeshQuad> parsed = parseQuads(json.getAsJsonArray("quads"));
        List<MeshQuad> low = parseQuads(json.getAsJsonArray("low"));
        return new MeshUnbakedModel(slots, transforms, parsed, low);
    }

    /** 把模型 JSON 里的一个面数组（每条 20 个数：四角各 xyzuv）解析成网格面；空数组返回空表。 */
    private static List<MeshQuad> parseQuads(JsonArray quadArray) {
        if (quadArray == null || quadArray.isEmpty()) {
            return List.of();
        }
        List<MeshQuad> parsed = new ArrayList<>(quadArray.size());
        for (JsonElement element : quadArray) {
            JsonArray q = element.getAsJsonArray();
            float[] positions = new float[12];
            float[] uvs = new float[8];
            for (int i = 0; i < 4; i++) {
                int o = i * 5;
                positions[i * 3] = q.get(o).getAsFloat() / 16.0F;
                positions[i * 3 + 1] = q.get(o + 1).getAsFloat() / 16.0F;
                positions[i * 3 + 2] = q.get(o + 2).getAsFloat() / 16.0F;
                uvs[i * 2] = q.get(o + 3).getAsFloat();
                uvs[i * 2 + 1] = q.get(o + 4).getAsFloat();
            }
            parsed.add(new MeshQuad(positions, uvs, facing(positions)));
        }
        return parsed;
    }

    /** 模型加载完成时登记，资源重载会重新走一遍这里。 */
    public static void registerMesh(Identifier modelId, MeshUnbakedModel mesh) {
        BY_MODEL_ID.put(modelId, mesh);
    }

    /**
     * 某个物品（防弹胸挂）的低模。物品模型按本模组的约定放在 {@code models/item/<物品名>.json}，
     * 所以物品 {@code 命名空间:物品名} 对应的模型 id 就是 {@code 命名空间:item/物品名}。
     * 不是这种网格模型、或者还没烘焙好时返回 null，调用方跳过绘制即可。
     */
    public static LowDetail lowDetailFor(Item item) {
        if (item == null) {
            return null;
        }
        Identifier modelId = MODEL_ID_BY_ITEM.get(item);
        if (modelId == null) {
            Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
            if (itemId == null) {
                return null;
            }
            modelId = Identifier.fromNamespaceAndPath(itemId.getNamespace(), "item/" + itemId.getPath());
            MODEL_ID_BY_ITEM.put(item, modelId);
        }
        MeshUnbakedModel mesh = BY_MODEL_ID.get(modelId);
        return mesh == null ? null : mesh.lowDetail;
    }

    @Override
    public Boolean ambientOcclusion() {
        return Boolean.FALSE;
    }

    @Override
    public GuiLight guiLight() {
        return GuiLight.FRONT;
    }

    @Override
    public ItemTransforms transforms() {
        return transforms;
    }

    @Override
    public TextureSlots.Data textureSlots() {
        return textureSlots;
    }

    @Override
    public Identifier parent() {
        return null;
    }

    @Override
    public UnbakedGeometry geometry() {
        return new UnbakedGeometry() {
            @Override
            public QuadCollection bake(TextureSlots slots, ModelBaker baker, ModelState state, ModelDebugName debugName) {
                Material.Baked material = baker.materials().resolveSlot(slots, "0", debugName);
                TextureAtlasSprite sprite = material.sprite();
                BakedQuad.MaterialInfo materialInfo =
                        BakedQuad.MaterialInfo.of(material, Transparency.NONE, -1, null, 0);
                QuadCollection.Builder builder = new QuadCollection.Builder();
                for (MeshQuad quad : MeshUnbakedModel.this.quads) {
                    builder.addUnculledFace(bakedQuad(quad, sprite, materialInfo));
                }
                MeshUnbakedModel.this.lowDetail = bakeLowDetail(sprite, materialInfo);
                return builder.build();
            }
        };
    }

    /** 同一份材质信息下把低模几何烘焙成 BakedQuad。 */
    private LowDetail bakeLowDetail(TextureAtlasSprite sprite, BakedQuad.MaterialInfo materialInfo) {
        List<MeshQuad> kept = this.lowQuads.isEmpty() ? pickLowDetailQuads() : this.lowQuads;
        List<BakedQuad> baked = new ArrayList<>(kept.size());
        for (MeshQuad quad : kept) {
            baked.add(bakedQuad(quad, sprite, materialInfo));
        }
        return new LowDetail(ItemQuads.split(baked), this.maxZ);
    }

    /**
     * 没有预烘焙低模（模型 JSON 里没有 {@code low} 字段）时的退路：从全部面里挑要保留的那些，
     * 按面积从大到小往里放，粗网格里每个小格子最多收 {@link #LOW_DETAIL_PER_CELL} 个面，
     * 格子太细就逐步放大，直到总面数不超过 {@link #LOW_DETAIL_QUADS}。
     *
     * <p>这样挑出来的面能铺满轮廓，但大平面会被撕开，细节多的模型（FCPC 那种）会破洞、
     * 贴图也糊，所以模组自带的模型都在烘焙阶段用 QEM 算好了低模，只有附加包模型才走这里。</p>
     */
    private List<MeshQuad> pickLowDetailQuads() {
        if (this.quads.size() <= LOW_DETAIL_QUADS) {
            return this.quads;
        }
        List<MeshQuad> byArea = new ArrayList<>(this.quads);
        byArea.sort(Comparator.comparingDouble(MeshQuad::area).reversed());
        float extent = Math.max(Math.max(this.maxX - this.minX, this.maxY - this.minY), this.maxZ - this.minZ);
        float cell = Math.max(1.0F / 16.0F, extent / 6.0F);
        for (int pass = 0; pass < LOW_DETAIL_PASSES; pass++) {
            Map<Long, Integer> perCell = new HashMap<>();
            List<MeshQuad> kept = new ArrayList<>();
            for (MeshQuad quad : byArea) {
                long key = cellKey(quad, cell);
                int count = perCell.getOrDefault(key, 0);
                if (count >= LOW_DETAIL_PER_CELL) {
                    continue;
                }
                perCell.put(key, count + 1);
                kept.add(quad);
            }
            if (kept.size() <= LOW_DETAIL_QUADS) {
                return kept;
            }
            cell *= 1.5F;
        }
        return List.of();
    }

    /** 面中心落在哪个粗网格格子里；坐标按包围盒最小角取整，再压进一个 long。 */
    private long cellKey(MeshQuad quad, float cell) {
        long cx = (long) Math.floor((quad.centerX() - this.minX) / cell) & 1023L;
        long cy = (long) Math.floor((quad.centerY() - this.minY) / cell) & 1023L;
        long cz = (long) Math.floor((quad.centerZ() - this.minZ) / cell) & 1023L;
        return (cx << 40) | (cy << 20) | cz;
    }

    private static BakedQuad bakedQuad(MeshQuad quad, TextureAtlasSprite sprite, BakedQuad.MaterialInfo materialInfo) {
        float[] p = quad.positions;
        float[] uv = quad.uvs;
        return new BakedQuad(
                new Vector3f(p[0], p[1], p[2]),
                new Vector3f(p[3], p[4], p[5]),
                new Vector3f(p[6], p[7], p[8]),
                new Vector3f(p[9], p[10], p[11]),
                UVPair.pack(sprite.getU(uv[0]), sprite.getV(uv[1])),
                UVPair.pack(sprite.getU(uv[2]), sprite.getV(uv[3])),
                UVPair.pack(sprite.getU(uv[4]), sprite.getV(uv[5])),
                UVPair.pack(sprite.getU(uv[6]), sprite.getV(uv[7])),
                quad.direction,
                materialInfo);
    }

    private static Direction facing(float[] p) {
        float ux = p[3] - p[0];
        float uy = p[4] - p[1];
        float uz = p[5] - p[2];
        float vx = p[6] - p[0];
        float vy = p[7] - p[1];
        float vz = p[8] - p[2];
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float ax = Math.abs(nx);
        float ay = Math.abs(ny);
        float az = Math.abs(nz);
        if (ax >= ay && ax >= az) {
            return nx >= 0.0F ? Direction.EAST : Direction.WEST;
        }
        if (ay >= az) {
            return ny >= 0.0F ? Direction.UP : Direction.DOWN;
        }
        return nz >= 0.0F ? Direction.SOUTH : Direction.NORTH;
    }

    private static ItemTransforms parseTransforms(JsonObject display) {
        ItemTransform thirdRight = readTransform(display, "thirdperson_righthand");
        ItemTransform thirdLeft = leftFallback(display, "thirdperson_lefthand", thirdRight);
        ItemTransform firstRight = readTransform(display, "firstperson_righthand");
        ItemTransform firstLeft = leftFallback(display, "firstperson_lefthand", firstRight);
        return new ItemTransforms(
                thirdLeft,
                thirdRight,
                firstLeft,
                firstRight,
                readTransform(display, "head"),
                readTransform(display, "gui"),
                readTransform(display, "ground"),
                readTransform(display, "fixed"),
                readTransform(display, "on_shelf"));
    }

    private static ItemTransform leftFallback(JsonObject display, String key, ItemTransform right) {
        ItemTransform left = readTransform(display, key);
        return left == ItemTransform.NO_TRANSFORM ? right : left;
    }

    private static ItemTransform readTransform(JsonObject display, String key) {
        if (display == null || !display.has(key)) {
            return ItemTransform.NO_TRANSFORM;
        }
        JsonElement element = display.get(key);
        if (!element.isJsonObject()) {
            return ItemTransform.NO_TRANSFORM;
        }
        JsonObject transform = element.getAsJsonObject();
        Vector3f rotation = vector(transform, "rotation", 0.0F, 0.0F, 0.0F);
        Vector3f translation = vector(transform, "translation", 0.0F, 0.0F, 0.0F);
        translation.mul(0.0625F);
        Vector3f scale = vector(transform, "scale", 1.0F, 1.0F, 1.0F);
        return new ItemTransform(rotation, translation, scale);
    }

    private static Vector3f vector(JsonObject object, String key, float dx, float dy, float dz) {
        if (!object.has(key)) {
            return new Vector3f(dx, dy, dz);
        }
        JsonArray array = object.getAsJsonArray(key);
        return new Vector3f(
                array.get(0).getAsFloat(),
                array.get(1).getAsFloat(),
                array.get(2).getAsFloat());
    }

    /** 一个四边形面：四个顶点坐标、四个 uv 和朝向。 */
    private record MeshQuad(float[] positions, float[] uvs, Direction direction) {
        float centerX() {
            return (this.positions[0] + this.positions[3] + this.positions[6] + this.positions[9]) * 0.25F;
        }

        float centerY() {
            return (this.positions[1] + this.positions[4] + this.positions[7] + this.positions[10]) * 0.25F;
        }

        float centerZ() {
            return (this.positions[2] + this.positions[5] + this.positions[8] + this.positions[11]) * 0.25F;
        }

        /** 四边形面积：拆成两个三角形算。 */
        double area() {
            return triangleArea(0, 1, 2) + triangleArea(0, 2, 3);
        }

        private double triangleArea(int a, int b, int c) {
            float ux = this.positions[b * 3] - this.positions[a * 3];
            float uy = this.positions[b * 3 + 1] - this.positions[a * 3 + 1];
            float uz = this.positions[b * 3 + 2] - this.positions[a * 3 + 2];
            float vx = this.positions[c * 3] - this.positions[a * 3];
            float vy = this.positions[c * 3 + 1] - this.positions[a * 3 + 1];
            float vz = this.positions[c * 3 + 2] - this.positions[a * 3 + 2];
            float nx = uy * vz - uz * vy;
            float ny = uz * vx - ux * vz;
            float nz = ux * vy - uy * vx;
            return 0.5 * Math.sqrt((double) nx * nx + (double) ny * ny + (double) nz * nz);
        }
    }
}
