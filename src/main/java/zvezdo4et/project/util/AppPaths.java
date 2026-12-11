package zvezdo4et.project.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Каталог настроек приложения.
 *
 * <p>Настройки НЕ лежат рядом с exe: установленное приложение находится в
 * Program Files, куда обычному пользователю запись запрещена (отсюда ошибки
 * «не удалось создать конфиг» у установленной версии). Используется каталог
 * пользователя: Windows — {@code %APPDATA%\StructureCopy\settings},
 * macOS — {@code ~/Library/Application Support/StructureCopy/settings},
 * прочие — {@code ~/.config/StructureCopy/settings}.</p>
 *
 * <p>Старый каталог {@code settings} рядом с рабочим каталогом (запуск из
 * папки проекта при разработке) один раз мигрирует в новый.</p>
 */
public final class AppPaths {
    private static boolean migrated;

    private AppPaths() {
    }

    public static synchronized File settingsDir() {
        File dir = new File(baseDir(), "settings");
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        migrateLegacy(dir);
        return dir;
    }

    private static File baseDir() {
        String appData = System.getenv("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return new File(appData, "StructureCopy");
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        String home = System.getProperty("user.home", ".");
        if (os.contains("win")) {
            return new File(home, "AppData/Roaming/StructureCopy");
        }
        if (os.contains("mac")) {
            return new File(home, "Library/Application Support/StructureCopy");
        }
        return new File(home, ".config/StructureCopy");
    }

    private static void migrateLegacy(File targetDir) {
        if (migrated) return;
        migrated = true;
        try {
            File legacy = new File("settings");
            if (!legacy.isDirectory()) return;
            if (legacy.getCanonicalFile().equals(targetDir.getCanonicalFile())) return;
            for (String name : new String[]{"ignore_config.xml", "recent_folders.txt", "export_path.txt"}) {
                File src = new File(legacy, name);
                File dst = new File(targetDir, name);
                if (src.isFile() && !dst.exists()) {
                    Files.copy(src.toPath(), dst.toPath());
                }
            }
        } catch (IOException ignored) {
            // Старое не перенеслось — приложение создаст конфиг по умолчанию.
        }
    }
}
