package zvezdo4et.project.util;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Чтение и запись списка игнорирования ({@code settings/ignore_config.xml}).
 *
 * <p>Записи хранятся нормализованными (нижний регистр, без ведущей точки) в тегах
 * {@code <item>}; читаются и {@code <item>}, и {@code <ext>} ради совместимости
 * с конфигами, сохранёнными старыми версиями.</p>
 */
public final class IgnoreConfigStore {
    private IgnoreConfigStore() {
    }

    /** Все записи конфига в порядке файла, без дублей. Отсутствующий файл — пустой список. */
    public static List<String> loadEntries(File configFile)
            throws IOException, ParserConfigurationException, SAXException {
        if (configFile == null || !configFile.isFile()) return List.of();

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        try {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        } catch (ParserConfigurationException ignored) {
            // Старый парсер без защитных флагов: простой конфиг он прочитает.
        }
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);

        Document doc = factory.newDocumentBuilder().parse(configFile);
        doc.getDocumentElement().normalize();

        Set<String> entries = new LinkedHashSet<>();
        collect(entries, doc.getElementsByTagName("item"));
        collect(entries, doc.getElementsByTagName("ext"));
        return new ArrayList<>(entries);
    }

    private static String normalizeEntry(String raw) {
        if (raw == null) return "";
        return (raw.contains("/") || raw.contains("\\"))
                ? IgnoreRules.normalizePath(raw)
                : IgnoreRules.normalize(raw);
    }

    private static void collect(Set<String> entries, NodeList nodes) {
        for (int i = 0; i < nodes.getLength(); i++) {
            String value = normalizeEntry(nodes.item(i).getTextContent());
            if (!value.isEmpty()) {
                entries.add(value);
            }
        }
    }

    /** Переписывает конфиг целиком: нормализованные записи без дублей, родительские папки создаются. */
    public static void saveEntries(File configFile, Collection<String> entries)
            throws Exception {
        if (configFile == null) {
            throw new IOException("Не указан файл конфига");
        }
        File parent = configFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Не удалось создать папку " + parent.getAbsolutePath());
        }

        Set<String> normalized = new LinkedHashSet<>();
        if (entries != null) {
            for (String entry : entries) {
                String value = normalizeEntry(entry);
                if (!value.isEmpty()) {
                    normalized.add(value);
                }
            }
        }

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        Document doc = factory.newDocumentBuilder().newDocument();
        Element root = doc.createElement("ignore");
        doc.appendChild(root);
        for (String entry : normalized) {
            Element element = doc.createElement("item");
            element.setTextContent(entry);
            root.appendChild(element);
        }

        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4");
        transformer.transform(new DOMSource(doc), new StreamResult(configFile));
    }

    /**
     * Добавляет записи к существующему конфигу и возвращает, сколько реально добавилось
     * (уже имеющиеся и пустые не считаются). Если нового ничего нет, файл не трогается.
     */
    public static int addEntries(File configFile, Collection<String> newEntries)
            throws Exception {
        if (newEntries == null || newEntries.isEmpty()) return 0;
        List<String> existing = new ArrayList<>(loadEntries(configFile));
        Set<String> known = new LinkedHashSet<>(existing);
        int added = 0;
        for (String entry : newEntries) {
            String value = normalizeEntry(entry);
            if (!value.isEmpty() && known.add(value)) {
                existing.add(value);
                added++;
            }
        }
        if (added > 0) {
            saveEntries(configFile, existing);
        }
        return added;
    }
}
