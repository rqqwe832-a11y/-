package dev.pvpglass;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

final class Textures {
    record Group(String id, String name, List<String> files) {}

    static final List<Group> GROUPS = new ArrayList<>();
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("pvpglass");

    private static void add(String id, String name, String... files) {
        GROUPS.add(new Group(id, name, List.of(files)));
    }

    static {
        add("swords", "Мечи", "item/wooden_sword", "item/stone_sword", "item/copper_sword", "item/iron_sword",
                "item/golden_sword", "item/diamond_sword", "item/netherite_sword");
        add("fire", "Огонь", "block/fire_0", "block/fire_1", "block/soul_fire_0", "block/soul_fire_1");
        add("axes", "Топоры", "item/iron_axe", "item/diamond_axe", "item/netherite_axe");
        add("mace", "Булава", "item/mace");
        add("bow", "Лук", "item/bow", "item/bow_pulling_0", "item/bow_pulling_1", "item/bow_pulling_2");
        add("crossbow", "Арбалет", "item/crossbow_standby", "item/crossbow_pulling_0", "item/crossbow_pulling_1",
                "item/crossbow_pulling_2", "item/crossbow_arrow", "item/crossbow_firework");
        add("totem", "Тотем", "item/totem_of_undying");
        add("crystal", "Кристалл", "item/end_crystal", "entity/end_crystal/end_crystal");
        add("pearl", "Эндер-жемчуг", "item/ender_pearl");
        add("apple", "Зол. яблоко", "item/golden_apple");
        add("shield", "Щит", "entity/shield/shield_base_nopattern", "entity/shield_base_nopattern");
    }

    static Path custom(String file) {
        return DIR.resolve("custom").resolve(file + ".png");
    }

    static boolean exists(String file) {
        try (var in = vanilla(file + ".png")) {
            return in != null;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean animated(String file) {
        try (var in = vanilla(file + ".png.mcmeta")) {
            return in != null && file.startsWith("block/");
        } catch (IOException e) {
            return false;
        }
    }

    record Image(int w, int h, int[] px) {}

    /** Читает PNG (не больше 64x64), у анимации берёт первый кадр. */
    static Image read(InputStream in, boolean firstFrame) throws IOException {
        try (in; NativeImage img = NativeImage.read(in)) {
            int sw = img.getWidth(), sh = firstFrame ? Math.min(img.getWidth(), img.getHeight()) : img.getHeight();
            int w = Math.min(64, sw), h = Math.min(64, sh);
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x * sw / w, y * sh / h);
            return new Image(w, h, px);
        }
    }

    static Image load(String file) throws IOException {
        Path own = custom(file);
        InputStream in = Files.exists(own) ? Files.newInputStream(own) : vanilla(file + ".png");
        if (in == null) throw new FileNotFoundException(file);
        return read(in, animated(file));
    }

    static void save(String file, Image image) throws IOException {
        int frames = 1;
        if (animated(file)) {
            try (var in = vanilla(file + ".png"); NativeImage original = NativeImage.read(in)) {
                frames = original.getHeight() / original.getWidth();
            }
        }
        Path to = custom(file);
        Files.createDirectories(to.getParent());
        try (NativeImage img = new NativeImage(image.w(), image.h() * frames, true)) {
            for (int f = 0; f < frames; f++)
                for (int y = 0; y < image.h(); y++)
                    for (int x = 0; x < image.w(); x++) img.setPixel(x, f * image.h() + y, image.px()[y * image.w() + x]);
            img.writeToFile(to);
        }
        apply();
    }

    static void apply() throws IOException {
        Minecraft mc = Minecraft.getInstance();
        Files.createDirectories(DIR.resolve("custom"));
        Path pack = mc.getResourcePackDirectory().resolve("pvpglass");
        if (Files.exists(pack)) {
            try (var walk = Files.walk(pack)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
        Path textures = pack.resolve("assets/minecraft/textures");
        Files.createDirectories(textures);
        var format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + "," + format.minor() + "]";
        Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"PvP Glass\",\"min_format\":"
                + version + ",\"max_format\":" + version + "}}");

        // Свои PNG из config/pvpglass/custom
        Path custom = DIR.resolve("custom");
        try (var walk = Files.walk(custom)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                String rel = custom.relativize(p).toString().replace('\\', '/');
                Path to = textures.resolve(rel);
                Files.createDirectories(to.getParent());
                Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                if (rel.endsWith(".png")) copyMeta(textures, rel.substring(0, rel.length() - 4));
            }
        }

        var repo = mc.getResourcePackRepository();
        repo.reload();
        if (repo.getSelectedIds().contains("file/pvpglass")) {
            mc.reloadResourcePacks();
        } else {
            repo.addPack("file/pvpglass");
            mc.options.updateResourcePacks(repo);
        }
    }

    private static InputStream vanilla(String path) throws IOException {
        var res = Minecraft.getInstance().getVanillaPackResources()
                .getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/" + path));
        return res == null ? null : res.get();
    }

    // Без .mcmeta анимированная текстура (огонь) ломается
    private static void copyMeta(Path textures, String file) throws IOException {
        Path to = textures.resolve(file + ".png.mcmeta");
        if (Files.exists(to)) return;
        try (InputStream in = vanilla(file + ".png.mcmeta")) {
            if (in != null) Files.copy(in, to);
        }
    }
}
