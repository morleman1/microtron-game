package com.morleman.microtron.data;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.spec.SecretKeySpec;

import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.models.ShopItem;

public class SaveManager {

    private static final Logger LOG = Logger.getLogger(SaveManager.class.getName());

    private static final String FILE_NAME = "microtron_save.dat";
    private static final String SAVE_PATH_PROPERTY = "microtron.save.path";
    private static final byte[] KEY = "M1cr0tr0n$3cur3K".getBytes(); // 16 bytes for AES

    private int coins = 0;
    private final Set<String> unlockedItems = new HashSet<>();
    private final Set<String> activeItems = new HashSet<>();
    private final Object lock = new Object();

    private static final SaveManager INSTANCE = new SaveManager();

    private SaveManager() {
        load();
    }

    public static SaveManager getInstance() {
        return INSTANCE;
    }

    public int getCoins() {
        synchronized (lock) {
            return coins;
        }
    }

    public void addCoins(int amount) {
        synchronized (lock) {
            this.coins += amount;
            if (this.coins < 0) this.coins = 0;
            save();
        }
    }

    public void setCoins(int amount) {
        synchronized (lock) {
            this.coins = amount;
            if (this.coins < 0) this.coins = 0;
            save();
        }
    }

    public boolean hasItem(String id) {
        if (id == null) return false;
        synchronized (lock) {
            return unlockedItems.contains(id);
        }
    }

    public void unlockItem(String id) {
        if (id == null || id.isBlank()) return;
        synchronized (lock) {
            unlockedItems.add(id);
            save();
        }
    }

    public boolean tryPurchaseItem(ShopItem item) {
        if (item == null) {
            return false;
        }
        return tryPurchaseItem(item.getId(), item.getPrice());
    }

    public boolean tryPurchaseItem(String id, int price) {
        if (id == null || id.isBlank() || price < 0) {
            return false;
        }
        synchronized (lock) {
            if (unlockedItems.contains(id)) {
                return false;
            }
            if (coins < price) {
                return false;
            }

            coins -= price;
            unlockedItems.add(id);
            save();
            return true;
        }
    }

    public Set<String> getUnlockedItems() {
        synchronized (lock) {
            return Collections.unmodifiableSet(new HashSet<>(unlockedItems));
        }
    }

    public boolean isActive(String id) {
        if (id == null) return false;
        synchronized (lock) {
            return activeItems.contains(id);
        }
    }

    public void toggleActive(String id) {
        if (id == null || id.isBlank()) return;
        synchronized (lock) {
            if (activeItems.contains(id)) {
                activeItems.remove(id);
            } else {
                // Deselect other items of the same type if mutually exclusive.
                // We assume items sharing a prefix are mutually exclusive (e.g. sound_).
                if (id.startsWith("sound_")) {
                    activeItems.removeIf(item -> item.startsWith("sound_"));
                }
                if (Catalogs.isMusicItemId(id)) {
                    activeItems.removeIf(Catalogs::isMusicItemId);
                }
                if (id.startsWith("startup-")) {
                    activeItems.removeIf(item -> item.startsWith("startup-"));
                }
                activeItems.add(id);
            }
            save();
        }
    }

    public Set<String> getActiveItems() {
        synchronized (lock) {
            return Collections.unmodifiableSet(new HashSet<>(activeItems));
        }
    }

    private void load() {
        synchronized (lock) {
            Path path = resolveLoadPath();
            if (!Files.exists(path)) {
                return;
            }

            try {
                SecretKeySpec secretKey = new SecretKeySpec(KEY, "AES");
                Cipher cipher = Cipher.getInstance("AES");
                cipher.init(Cipher.DECRYPT_MODE, secretKey);

                try (InputStream fis = Files.newInputStream(path);
                     CipherInputStream cis = new CipherInputStream(fis, cipher);
                     DataInputStream dis = new DataInputStream(cis)) {

                    resetToDefaults();
                    coins = dis.readInt();
                    int itemCount = dis.readInt();
                    for (int i = 0; i < itemCount; i++) {
                        unlockedItems.add(dis.readUTF());
                    }

                    // Read active items (if future-compatible)
                    if (dis.available() > 0) {
                        try {
                            int activeCount = dis.readInt();
                            for (int i = 0; i < activeCount; i++) {
                                activeItems.add(dis.readUTF());
                            }
                        } catch (java.io.IOException ignored) {
                            // EOF or old parse format exception handled
                        }
                    }
                }
            } catch (java.io.IOException | java.security.GeneralSecurityException | IllegalArgumentException e) {
                LOG.log(Level.WARNING, "Failed to load save file from " + path + ". Resetting to defaults.", e);
                resetToDefaults();
                save();
            }
        }
    }

    private void save() {
        synchronized (lock) {
            Path path = resolveSavePath();
            ensureParentDirectory(path);
            try {
                SecretKeySpec secretKey = new SecretKeySpec(KEY, "AES");
                Cipher cipher = Cipher.getInstance("AES");
                cipher.init(Cipher.ENCRYPT_MODE, secretKey);

                try (FileOutputStream fos = new FileOutputStream(path.toFile());
                     CipherOutputStream cos = new CipherOutputStream(fos, cipher);
                     DataOutputStream dos = new DataOutputStream(cos)) {

                    dos.writeInt(coins);
                    dos.writeInt(unlockedItems.size());
                    for (String item : unlockedItems) {
                        dos.writeUTF(item);
                    }
                    dos.writeInt(activeItems.size());
                    for (String item : activeItems) {
                        dos.writeUTF(item);
                    }
                }
            } catch (java.io.IOException | java.security.GeneralSecurityException | IllegalArgumentException e) {
                LOG.log(Level.WARNING, "Failed to save file to " + path, e);
            }
        }
    }

    private static Path resolveLoadPath() {
        return localSavePath();
    }

    private static Path resolveSavePath() {
        return localSavePath();
    }

    private static Path localSavePath() {
        String override = System.getProperty(SAVE_PATH_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        Path appDir = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        return appDir.resolve(FILE_NAME);
    }

    private static void ensureParentDirectory(Path path) {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (java.io.IOException e) {
            LOG.log(Level.WARNING, "Failed to create save directory for path " + path, e);
        }
    }

    private void resetToDefaults() {
        coins = 0;
        unlockedItems.clear();
        activeItems.clear();
    }
}
