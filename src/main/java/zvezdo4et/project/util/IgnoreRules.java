package zvezdo4et.project.util;

import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Правила игнорирования имён файлов/папок, расширений и конкретных путей.
 *
 * <p>Все сравнения регистронезависимые, ведущая точка в расширении не имеет значения:
 * {@code exe}, {@code .exe} и {@code EXE} означают одно и то же. Запись {@code tar.gz}
 * отсекает {@code archive.tar.gz} целиком.</p>
 *
 * <p>Запись с разделителем ({@code target/out.class}) — конкретный путь: она совпадает
 * только с файлами, чей путь заканчивается этим относительным путём, а не с любыми
 * одноимёнными файлами и не с расширениями.</p>
 */
public final class IgnoreRules {
    private final Set<String> names = new HashSet<>();
    private final Set<String> extensions = new HashSet<>();
    private final Set<String> paths = new HashSet<>();

    private IgnoreRules() {
    }

    public static IgnoreRules empty() {
        return new IgnoreRules();
    }

    /**
     * Записи без разделителя считаются и именами, и расширениями.
     * Записи с разделителем ({@code target/out.class}) — конкретные относительные пути.
     */
    public static IgnoreRules fromEntries(Collection<String> entries) {
        IgnoreRules rules = new IgnoreRules();
        if (entries == null) return rules;
        for (String entry : entries) {
            if (isPathLike(entry)) {
                String path = normalizePath(entry);
                if (!path.isEmpty()) rules.paths.add(path);
                continue;
            }
            String value = normalize(entry);
            if (value.isEmpty()) continue;
            rules.names.add(value);
            rules.extensions.add(value);
        }
        return rules;
    }

    private static boolean isPathLike(String entry) {
        return entry != null && (entry.contains("/") || entry.contains("\\"));
    }

    /**
     * Единый вид относительного пути: нижний регистр, прямые слэши,
     * без ведущих {@code ./} и {@code /} и без хвостового слэша.
     */
    public static String normalizePath(String raw) {
        if (raw == null) return "";
        String value = raw.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        while (value.startsWith("./")) value = value.substring(2);
        while (value.startsWith("/")) value = value.substring(1);
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    /**
     * Читает конфиг вида {@code <ignore><item>...</item><ext>...</ext></ignore>}.
     * {@code item} — имя файла/папки, {@code ext} — расширение. Для совместимости
     * со старыми конфигами каждая запись {@code item} тоже работает как расширение.
     */
    public static IgnoreRules fromFile(File configFile)
            throws IOException, ParserConfigurationException, SAXException {
        IgnoreRules rules = new IgnoreRules();
        if (configFile == null || !configFile.isFile()) return rules;

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        } catch (ParserConfigurationException ignored) {
            // Старый парсер без этих защитных флагов: простой конфиг он прочитает.
        }
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);

        Document doc = factory.newDocumentBuilder().parse(configFile);
        doc.getDocumentElement().normalize();

        addAll(rules, doc.getElementsByTagName("item"), false);
        addAll(rules, doc.getElementsByTagName("ext"), true);
        return rules;
    }

    private static void addAll(IgnoreRules rules, NodeList nodes, boolean extensionOnly) {
        for (int i = 0; i < nodes.getLength(); i++) {
            String raw = nodes.item(i).getTextContent();
            if (isPathLike(raw)) {
                String path = normalizePath(raw);
                if (!path.isEmpty()) rules.paths.add(path);
                continue;
            }
            String value = normalize(raw);
            if (value.isEmpty()) continue;
            if (!extensionOnly) rules.names.add(value);
            rules.extensions.add(value);
        }
    }

    /** Приводит запись к единому виду: нижний регистр, без ведущих точек и пробелов. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String value = raw.trim().toLowerCase(Locale.ROOT);
        while (value.startsWith(".")) {
            value = value.substring(1);
        }
        return value;
    }

    public boolean matches(File file) {
        if (file == null) return false;
        if (matchesName(file.getName())) return true;
        if (paths.isEmpty()) return false;
        String filePath = file.getPath().replace('\\', '/').toLowerCase(Locale.ROOT);
        for (String path : paths) {
            // Точный путь, сама папка или любой файл внутри неё.
            if (filePath.equals(path) || filePath.endsWith("/" + path)
                    || filePath.contains("/" + path + "/")) {
                return true;
            }
        }
        return false;
    }

    public boolean matchesName(String name) {
        String value = normalize(name);
        if (value.isEmpty()) return false;
        if (names.contains(value)) return true;
        for (String extension : extensions) {
            if (value.equals(extension) || value.endsWith("." + extension)) {
                return true;
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return names.isEmpty() && extensions.isEmpty() && paths.isEmpty();
    }

    /** Что именно добавлять в игнор-лист для файла или папки. */
    public enum AddMode {
        /**
         * Папка — её собственный относительный путь и конкретные файлы внутри неё
         * (без расширений); файл — его имя и расширения (обычное и составное).
         */
        SMART,
        /** Только имя файла или папки. */
        NAME,
        /** Только расширения файла (у папок расширений нет). */
        EXTENSION,
        /**
         * Только конкретный путь: папка — её относительный путь без файлов внутри,
         * файл — его относительный путь.
         */
        FOLDER_PATH
    }

    /**
     * Записи игнор-листа для этого файла/папки в выбранном режиме.
     * Для папки в режиме {@link AddMode#SMART} пути строятся от её родительской папки.
     * Значения ещё не нормализованы — нормализацию делает {@link #normalize}.
     */
    public static List<String> entriesForFile(File file, AddMode mode) {
        File base = file == null ? null : file.getAbsoluteFile().getParentFile();
        return entriesForFile(file, mode, base);
    }

    /**
     * То же, но конкретные файлы папки перечисляются относительно {@code base}
     * (обычно — корня выбранного дерева проекта).
     */
    public static List<String> entriesForFile(File file, AddMode mode, File base) {
        if (file == null || mode == null) return List.of();
        String name = file.getName();
        if (name.isEmpty()) return List.of();
        if (file.isDirectory()) {
            return switch (mode) {
                case EXTENSION -> List.of();
                case NAME -> List.of(name);
                case FOLDER_PATH -> {
                    String folderPath = folderEntryPath(file, base);
                    yield folderPath.isEmpty() ? List.of() : List.of(folderPath);
                }
                case SMART -> {
                    // Сама папка (её относительный путь) + конкретные файлы внутри неё.
                    List<String> entries = new ArrayList<>();
                    String folderPath = folderEntryPath(file, base);
                    if (!folderPath.isEmpty()) {
                        entries.add(folderPath);
                    }
                    entries.addAll(concreteFileEntries(file, base));
                    yield List.copyOf(entries);
                }
            };
        }
        return switch (mode) {
            case NAME -> List.of(name);
            case EXTENSION -> extensionsOf(name);
            case FOLDER_PATH -> {
                String filePath = relativePath(file, base);
                yield List.of(filePath.isEmpty() ? name : filePath);
            }
            case SMART -> {
                List<String> entries = new ArrayList<>();
                entries.add(name);
                entries.addAll(extensionsOf(name));
                yield List.copyOf(entries);
            }
        };
    }

    /**
     * Относительный путь самой папки для записи в игнор-лист. Считается от родителя
     * базы, чтобы запись была минимум из двух сегментов ({@code корень/папка}):
     * односегментная запись — это имя и по содержимому она не матчится.
     */
    private static String folderEntryPath(File folder, File base) {
        File effectiveBase = base != null ? base.getAbsoluteFile().getParentFile() : null;
        return relativePath(folder, effectiveBase);
    }

    /** Путь файла относительно базы (прямые слэши); пустая строка, если файл равен базе. */
    private static String relativePath(File file, File base) {
        Path path = file.toPath().toAbsolutePath().normalize();
        Path basePath = base != null
                ? base.toPath().toAbsolutePath().normalize()
                : path.getParent();
        if (basePath == null) return file.getName();
        try {
            String rel = basePath.relativize(path).toString().replace('\\', '/');
            return (rel.isEmpty() || rel.equals(".")) ? "" : rel;
        } catch (IllegalArgumentException e) {
            return file.getName();
        }
    }

    /**
     * Конкретные файлы папки рекурсивно, путями относительно {@code base}
     * (если {@code base} не задан или не предок — относительно самой папки).
     * Расширения отдельно не добавляются. Символические ссылки на папки не обходятся.
     */
    public static List<String> concreteFileEntries(File folder, File base) {
        if (folder == null || !folder.isDirectory()) return List.of();
        Path rootPath = folder.toPath().toAbsolutePath().normalize();
        Path basePath = base != null
                ? base.toPath().toAbsolutePath().normalize() : rootPath;
        List<String> entries = new ArrayList<>();
        try (Stream<Path> stream = Files.walk(rootPath)) {
            stream.filter(Files::isRegularFile).forEach(path -> {
                Path relative;
                try {
                    relative = basePath.relativize(path);
                    if (relative.toString().startsWith("..")) {
                        relative = rootPath.relativize(path);
                    }
                } catch (IllegalArgumentException e) {
                    relative = rootPath.relativize(path);
                }
                entries.add(relative.toString().replace('\\', '/'));
            });
        } catch (IOException e) {
            // Частичный список всё равно лучше, чем ничего.
        }
        Collections.sort(entries);
        return List.copyOf(entries);
    }

    /** Расширения имени: последнее ({@code gz}) и составное ({@code tar.gz}), если отличается. */
    private static List<String> extensionsOf(String name) {
        Set<String> extensions = new LinkedHashSet<>();
        int lastDot = name.lastIndexOf('.');
        if (lastDot > 0 && lastDot < name.length() - 1) {
            extensions.add(name.substring(lastDot + 1));
        }
        int firstDot = name.indexOf('.');
        if (firstDot > 0 && firstDot != lastDot && firstDot < name.length() - 1) {
            extensions.add(name.substring(firstDot + 1));
        }
        return new ArrayList<>(extensions);
    }

    /**
     * Разбирает пользовательский ввод из нескольких записей:
     * разделители — запятая, точка с запятой и переносы строк.
     * Записи нормализуются, дубли и пустые отбрасываются, порядок сохраняется.
     */
    public static List<String> parseEntries(String text) {
        if (text == null) return List.of();
        Set<String> entries = new LinkedHashSet<>();
        for (String part : text.split("[,;\\r\\n]+")) {
            String value = isPathLike(part) ? normalizePath(part) : normalize(part);
            if (!value.isEmpty()) {
                entries.add(value);
            }
        }
        return new ArrayList<>(entries);
    }
}
