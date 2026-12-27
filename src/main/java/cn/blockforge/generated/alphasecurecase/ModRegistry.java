package cn.blockforge.generated.alphasecurecase;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据驱动的安全箱注册表：启动时扫描 data/alpha_secure_case/secure_case/*.json，
 * 按每个 JSON 里声明的宽度、高度和发放规则注册对应物品。
 * 新增安全箱只需要加一个 JSON 数据文件，再补上物品模型、贴图和语言文件。
 */
public final class ModRegistry {
    public static final String CASE_PATH = "data/" + GeneratedMod.MOD_ID + "/secure_case";
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    private static final int MAX_GRID_WIDTH = 4;
    private static final int MAX_GRID_HEIGHT = 5;

    private static final List<SecureCaseDefinition> ORDERED = new ArrayList<>();
    private static final Map<Identifier, SecureCaseDefinition> BY_ID = new LinkedHashMap<>();
    private static int maxStorageWidth = 1;
    private static int maxStorageHeight = 1;
    private static double maxWeight = 0.0;
    private static SecureCaseDefinition starter;

    private ModRegistry() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(GeneratedMod.MOD_ID, path);
    }

    public static void init() {
        if (!ORDERED.isEmpty()) {
            return;
        }
        List<SecureCaseDefinition> loaded = new ArrayList<>();
        for (Map.Entry<String, String> entry : collectJsonFiles(CASE_PATH).entrySet()) {
            SecureCaseDefinition definition = parse(entry.getKey(), entry.getValue());
            if (definition != null) {
                loaded.add(definition);
            }
        }
        if (loaded.isEmpty()) {
            throw new IllegalStateException("No secure case definitions found under " + CASE_PATH);
        }
        loaded.sort((a, b) -> a.name().compareTo(b.name()));
        for (SecureCaseDefinition definition : loaded) {
            ORDERED.add(definition);
            BY_ID.put(definition.id(), definition);
            maxStorageWidth = Math.max(maxStorageWidth, definition.totalColumns());
            maxStorageHeight = Math.max(maxStorageHeight, definition.height());
            maxWeight = Math.max(maxWeight, definition.weight());
            registerItem(definition);
        }
        starter = ORDERED.stream()
                .filter(SecureCaseDefinition::grantOnFirstJoin)
                .findFirst()
                .orElse(ORDERED.get(0));
        LOGGER.info("Registered {} secure case(s), grid {}x{}: {}", ORDERED.size(),
                maxStorageWidth, maxStorageHeight,
                ORDERED.stream().map(SecureCaseDefinition::name).toList());
    }

    private static SecureCaseDefinition parse(String name, String json) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            int width = object.has("width") ? object.get("width").getAsInt() : 2;
            int height = object.has("height") ? object.get("height").getAsInt() : 2;
            int extraWidth = object.has("extra_width") ? object.get("extra_width").getAsInt() : 0;
            int extraHeight = object.has("extra_height") ? object.get("extra_height").getAsInt() : 0;
            if (width < 1 || height < 1 || width + extraWidth > MAX_GRID_WIDTH || height > MAX_GRID_HEIGHT
                    || extraWidth < 0 || extraHeight < 0) {
                LOGGER.error("Secure case '{}' has unsupported size {}x{}+{}x{} (grid capped {} x {})",
                        name, width, height, extraWidth, extraHeight, MAX_GRID_WIDTH, MAX_GRID_HEIGHT);
                return null;
            }
            boolean grant = object.has("grant_on_first_join")
                    && object.get("grant_on_first_join").getAsBoolean();
            String remarkKey = object.has("remark_key") && object.get("remark_key").isJsonPrimitive()
                    ? object.get("remark_key").getAsString().trim()
                    : null;
            double weight = object.has("weight") && object.get("weight").isJsonPrimitive()
                    ? object.get("weight").getAsDouble()
                    : Math.max(1, width * height + extraWidth * extraHeight);
            List<String> remark = new ArrayList<>();
            if (object.has("remark")) {
                JsonElement element = object.get("remark");
                if (element.isJsonPrimitive()) {
                    addRemarkLines(remark, element.getAsString());
                } else if (element.isJsonArray()) {
                    for (JsonElement line : element.getAsJsonArray()) {
                        if (line.isJsonPrimitive()) {
                            addRemarkLines(remark, line.getAsString());
                        }
                    }
                }
            }
            return new SecureCaseDefinition(name, width, height, extraWidth, extraHeight,
                    grant, weight, remarkKey, remark);
        } catch (RuntimeException e) {
            LOGGER.error("Failed to parse secure case data file: {}", name, e);
            return null;
        }
    }

    /** remark 支持单个字符串或多行数组，字符串里的换行也按行拆开。 */
    private static void addRemarkLines(List<String> target, String text) {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                target.add(trimmed);
            }
        }
    }

    private static void registerItem(SecureCaseDefinition definition) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, definition.id());
        Item.Properties properties = new Item.Properties().stacksTo(1).setId(key);
        Item item = Registry.register(BuiltInRegistries.ITEM, key, new SecureCaseItem(properties, definition));
        definition.setItem(item);
    }

    /**
     * 扫描所有已加载模组（包括玩家自己写的附加包）里 path 目录下的 JSON 数据文件，
     * 返回 文件名（不含 .json）→ 文件内容，按文件名排序。
     * 同名文件以先扫描到的为准；模组容器里没找到，或者有模组的资源只挂在 classpath 上时再扫一遍 classpath。
     */
    public static Map<String, String> collectJsonFiles(String path) {
        Map<String, String> files = new TreeMap<>();
        try {
            for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
                container.findPath(path).ifPresent(directory -> collectFromDirectory(directory, files));
            }
        } catch (Throwable t) {
            LOGGER.warn("Mod container resource lookup failed for {}, falling back to classpath scan", path, t);
        }
        collectFromClasspath(path, files);
        return files;
    }

    private static void collectFromDirectory(Path directory, Map<String, String> files) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            for (Path file : stream.filter(Files::isRegularFile).toList()) {
                String fileName = file.getFileName().toString();
                if (!fileName.endsWith(".json")) {
                    continue;
                }
                String name = fileName.substring(0, fileName.length() - ".json".length());
                if (files.containsKey(name)) {
                    continue;
                }
                try {
                    files.put(name, Files.readString(file, StandardCharsets.UTF_8));
                } catch (IOException e) {
                    LOGGER.warn("Failed to read data file {}", file, e);
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to list data directory {}", directory, e);
        }
    }

    private static void collectFromClasspath(String path, Map<String, String> files) {
        try {
            Enumeration<URL> resources = ModRegistry.class.getClassLoader().getResources(path);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                if ("file".equals(url.getProtocol())) {
                    collectFromDirectory(Path.of(url.toURI()), files);
                } else if ("jar".equals(url.getProtocol())) {
                    JarURLConnection connection = (JarURLConnection) url.openConnection();
                    connection.setUseCaches(false);
                    try (JarFile jar = connection.getJarFile()) {
                        String prefix = path + "/";
                        Enumeration<JarEntry> entries = jar.entries();
                        while (entries.hasMoreElements()) {
                            String entry = entries.nextElement().getName();
                            if (entry.startsWith(prefix) && entry.endsWith(".json")
                                    && entry.indexOf('/', prefix.length()) < 0) {
                                String name = entry.substring(prefix.length(),
                                        entry.length() - ".json".length());
                                if (files.containsKey(name)) {
                                    continue;
                                }
                                try (InputStream stream = jar.getInputStream(jar.getEntry(entry))) {
                                    files.put(name, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to scan classpath for data files under {}", path, e);
        }
    }

    public static List<SecureCaseDefinition> cases() {
        return Collections.unmodifiableList(ORDERED);
    }

    public static SecureCaseDefinition caseById(Identifier id) {
        return BY_ID.get(id);
    }

    public static SecureCaseDefinition starterCase() {
        return starter;
    }

    public static int maxStorageWidth() {
        return maxStorageWidth;
    }

    public static int maxStorageHeight() {
        return maxStorageHeight;
    }

    public static int maxStorageSlots() {
        return maxStorageWidth * maxStorageHeight;
    }

    /** 所有安全箱里最重的重量（千克），用来把移动速度惩罚归一化到最多 -12%。 */
    public static double maxWeight() {
        return maxWeight;
    }
}
