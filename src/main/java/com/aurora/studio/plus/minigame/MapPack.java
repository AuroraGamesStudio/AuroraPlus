package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 从官网地图库下载小游戏地图（maps.json + 每张图一个 zip）。 */
public final class MapPack {

    private final AuroraPlusPlugin plugin;

    public MapPack(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public File root() {
        File file = new File(plugin.getDataFolder(), "minigames");
        if (!file.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            file.mkdirs();
        }
        return file;
    }

    public File worldsDir() {
        File file = new File(root(), "worlds");
        if (!file.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            file.mkdirs();
        }
        return file;
    }

    public String baseUrl() {
        String url = plugin.getConfig().getString("minigames.map-base-url",
                "https://api.catmeowgo.top/maps/");
        return url.endsWith("/") ? url : url + "/";
    }

    public record Entry(String id, String type, String name, String file, long size) {
    }

    /** 下载并为每张地图解压，返回处理条数。 */
    public int downloadAll(java.util.function.Consumer<String> progress) {
        try {
            int remoteVersion = manifestVersion();
            List<Entry> entries = manifest();
            File stamp = new File(root(), "pack-version.txt");
            int localVersion = 0;
            if (stamp.isFile()) {
                try {
                    localVersion = Integer.parseInt(java.nio.file.Files.readString(stamp.toPath()).trim());
                } catch (Throwable ignored) {
                }
            }
            if (localVersion != remoteVersion) {
                progress.accept("地图库版本 " + localVersion + " → " + remoteVersion + "，正在更新全部地图");
                for (Entry entry : entries) {
                    new File(worldsDir(), entry.id() + ".zip").delete();
                    deleteFolder(new File(worldsDir(), "mg_" + entry.id()));
                }
            }
            if (entries.isEmpty()) {
                progress.accept("地图库是空的（" + baseUrl() + "maps.json）");
                return 0;
            }
            int done = 0;
            for (Entry entry : entries) {
                File target = new File(worldsDir(), entry.id() + ".zip");
                if (!target.isFile() || target.length() < 1024) {
                    if (!download(baseUrl() + entry.file(), target)) {
                        progress.accept("下载失败：" + entry.id());
                        continue;
                    }
                }
                File folder = new File(worldsDir(), "mg_" + entry.id());
                if (!new File(folder, "arena.yml").isFile()) {
                    unzip(target, folder);
                }
                done++;
                progress.accept("已就绪 " + entry.name() + " (" + entry.type() + ")");
            }
            try {
                java.nio.file.Files.writeString(stamp.toPath(), String.valueOf(remoteVersion));
            } catch (Throwable ignored) {
            }
            return done;
        } catch (Throwable throwable) {
            progress.accept("地图库下载失败：" + throwable.getMessage());
            return 0;
        }
    }

    /** 地图库清单版本号，用来判断要不要整体更新。 */
    public int manifestVersion() {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl() + "maps.json").openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "AuroraPlus");
            try (InputStream in = connection.getInputStream();
                 InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                if (root.isJsonObject() && root.getAsJsonObject().has("version")) {
                    return root.getAsJsonObject().get("version").getAsInt();
                }
            } finally {
                connection.disconnect();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private void deleteFolder(File folder) {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                deleteFolder(file);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        folder.delete();
    }

    public List<Entry> manifest() throws Exception {
        List<Entry> list = new ArrayList<>();
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl() + "maps.json").openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", "AuroraPlus");
        try (InputStream in = connection.getInputStream();
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            JsonArray array = root.isJsonArray() ? root.getAsJsonArray()
                    : root.getAsJsonObject().getAsJsonArray("arenas");
            if (array == null) {
                return list;
            }
            for (JsonElement element : array) {
                JsonObject object = element.getAsJsonObject();
                list.add(new Entry(object.get("id").getAsString(),
                        object.has("type") ? object.get("type").getAsString() : "SPLEEF",
                        object.has("name") ? object.get("name").getAsString() : object.get("id").getAsString(),
                        object.has("file") ? object.get("file").getAsString() : object.get("id").getAsString() + ".zip",
                        object.has("size") ? object.get("size").getAsLong() : 0L));
            }
        } finally {
            connection.disconnect();
        }
        return list;
    }

    private boolean download(String url, File target) {
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(60000);
            connection.setRequestProperty("User-Agent", "AuroraPlus");
            if (connection.getResponseCode() != 200) {
                return false;
            }
            File parent = target.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                }
            }
            connection.disconnect();
            return target.length() > 1024;
        } catch (Throwable throwable) {
            plugin.getLogger().warning("下载地图失败 " + url + "：" + throwable.getMessage());
            return false;
        }
    }

    private void unzip(File zip, File destination) {
        try (ZipInputStream in = new ZipInputStream(new java.io.FileInputStream(zip))) {
            ZipEntry entry;
            byte[] buffer = new byte[16384];
            while ((entry = in.getNextEntry()) != null) {
                File target = new File(destination, entry.getName());
                if (!target.getCanonicalPath().startsWith(destination.getCanonicalPath())) {
                    continue;
                }
                if (entry.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.mkdirs();
                    continue;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                try (FileOutputStream out = new FileOutputStream(target)) {
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                    }
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("解压地图失败 " + zip.getName() + "：" + throwable.getMessage());
        }
    }
}