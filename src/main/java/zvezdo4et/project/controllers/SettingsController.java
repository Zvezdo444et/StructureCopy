package zvezdo4et.project.controllers;

import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTreeCell;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import zvezdo4et.project.util.AppPaths;
import zvezdo4et.project.util.IgnoreConfigStore;
import zvezdo4et.project.util.IgnoreRules;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Окно настроек игнор-листа. Список показывается компактными чипами:
 * клик — выбрать, двойной клик или правая кнопка — изменить/удалить.
 * Добавление: поле ввода (несколько записей через запятую, Enter),
 * массовый список, перетаскивание файлов из проводника, дерево проекта.
 * Изменения применяются после «Сохранить».
 */
public class SettingsController {

    @FXML private AnchorPane rootPane;
    @FXML private FlowPane chipsPane;
    @FXML private TextField searchField;
    @FXML private Label countLabel;
    @FXML private TextField inputTextField;
    @FXML private Button addBtn;
    @FXML private Button deleteBtn;
    @FXML private Button clearBtn;
    @FXML private Button bulkToggleBtn;
    @FXML private VBox bulkBox;
    @FXML private TextArea bulkArea;
    @FXML private Button saveBtn;
    @FXML private ToggleGroup dropModeGroup;
    @FXML private ToggleGroup treeModeGroup;

    @FXML private TreeView<File> ignoreTreeView;
    @FXML private Button chooseRootBtn;
    @FXML private Button addSelectedFromTreeBtn;
    @FXML private Label treeStatusLabel;

    private final ObservableList<String> ignoreData = FXCollections.observableArrayList();
    private final File configFile = new File(AppPaths.settingsDir(), "ignore_config.xml");
    private CopyController mainController;
    private File treeRoot;
    private IgnoreRules rules = IgnoreRules.empty();
    private String selectedEntry;

    public void setMainController(CopyController mainController) {
        this.mainController = mainController;
    }

    @FXML
    public void initialize() {
        ignoreData.addListener((ListChangeListener<String>) change -> {
            updateRules();
            renderChips();
            updateCountLabel();
        });

        inputTextField.setOnAction(this::addHandle);
        searchField.textProperty().addListener((obs, oldValue, newValue) -> {
            renderChips();
            updateCountLabel();
        });
        chipsPane.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                deleteHandle(null);
            }
        });

        initDragAndDrop();
        loadConfig();
        renderChips();
        updateCountLabel();
    }

    // ---------- Чипы списка ----------

    private String query() {
        return searchField == null ? "" : IgnoreRules.normalize(searchField.getText());
    }

    private void renderChips() {
        if (chipsPane == null) return;
        chipsPane.getChildren().clear();
        String q = query();
        for (String entry : ignoreData) {
            if (!q.isEmpty() && !entry.contains(q)) continue;
            Button chip = new Button(entry);
            chip.getStyleClass().add("chip-btn");
            if (entry.equals(selectedEntry)) {
                chip.getStyleClass().add("chip-selected");
            }
            chip.setUserData(entry);
            chip.setOnAction(e -> selectEntry(entry));
            chip.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2) editEntry(entry);
            });
            chip.setContextMenu(buildChipContextMenu(entry));
            chipsPane.getChildren().add(chip);
        }
    }

    private void selectEntry(String entry) {
        selectedEntry = entry.equals(selectedEntry) ? null : entry;
        renderChips();
    }

    private ContextMenu buildChipContextMenu(String entry) {
        ContextMenu menu = new ContextMenu();
        MenuItem editItem = new MenuItem("Изменить…");
        editItem.setOnAction(e -> editEntry(entry));
        MenuItem deleteItem = new MenuItem("Удалить");
        deleteItem.setOnAction(e -> {
            if (entry.equals(selectedEntry)) selectedEntry = null;
            ignoreData.remove(entry);
        });
        menu.getItems().addAll(editItem, deleteItem);
        return menu;
    }

    private void updateCountLabel() {
        if (countLabel == null) return;
        String q = query();
        String text = "Всего: " + ignoreData.size();
        if (!q.isEmpty()) {
            long found = ignoreData.stream().filter(e -> e.contains(q)).count();
            text += " · найдено: " + found;
        }
        countLabel.setText(text);
    }

    // ---------- Список: ввод и массовое добавление ----------

    @FXML
    void addHandle(ActionEvent event) {
        List<String> entries = IgnoreRules.parseEntries(inputTextField.getText());
        if (entries.isEmpty()) {
            showWarn("Введите имя файла/папки или расширение.\nНесколько записей — через запятую: exe, target, .log");
            return;
        }
        int added = 0;
        for (String entry : entries) {
            added += addUnique(entry);
        }
        if (added > 0) {
            inputTextField.clear();
        } else {
            showWarn("Такие записи уже есть в списке.");
        }
    }

    @FXML
    void toggleBulkHandle(ActionEvent event) {
        boolean show = !bulkBox.isVisible();
        bulkBox.setVisible(show);
        bulkBox.setManaged(show);
        bulkToggleBtn.setText(show ? "📋 Скрыть список" : "📋 Список…");
        if (show) bulkArea.requestFocus();
    }

    @FXML
    void bulkAddHandle(ActionEvent event) {
        List<String> entries = IgnoreRules.parseEntries(bulkArea.getText());
        if (entries.isEmpty()) {
            showWarn("Вставьте записи: каждая с новой строки или через запятую.");
            return;
        }
        int added = 0;
        for (String entry : entries) {
            added += addUnique(entry);
        }
        if (added > 0) {
            bulkArea.clear();
        } else {
            showWarn("Такие записи уже есть в списке.");
        }
    }

    @FXML
    void deleteHandle(ActionEvent event) {
        if (selectedEntry != null) {
            String removed = selectedEntry;
            selectedEntry = null;
            ignoreData.remove(removed);
        }
    }

    @FXML
    void clearHandle(ActionEvent event) {
        if (ignoreData.isEmpty()) {
            showWarn("Список уже пуст.");
            return;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Очистить список");
        alert.setHeaderText(null);
        alert.setContentText("Удалить все " + ignoreData.size() + " записей?\n"
                + "Не забудьте после этого нажать «Сохранить».");
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            selectedEntry = null;
            ignoreData.clear();
        }
    }

    private void editEntry(String entry) {
        if (entry == null) return;
        TextInputDialog dialog = new TextInputDialog(entry);
        dialog.setTitle("Изменить запись");
        dialog.setHeaderText(null);
        dialog.setContentText("Имя файла/папки или расширение:");
        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty()) return;
        String typed = result.get();
        String normalized = (typed.contains("/") || typed.contains("\\"))
                ? IgnoreRules.normalizePath(typed)
                : IgnoreRules.normalize(typed);
        if (normalized.isEmpty()) {
            showWarn("Запись не может быть пустой.");
            return;
        }
        if (!normalized.equals(entry) && ignoreData.contains(normalized)) {
            showWarn("Такая запись уже есть в списке.");
            return;
        }
        int index = ignoreData.indexOf(entry);
        if (index >= 0) {
            if (entry.equals(selectedEntry)) selectedEntry = normalized;
            ignoreData.set(index, normalized);
        }
    }

    // ---------- Перетаскивание файлов из проводника ----------

    private void initDragAndDrop() {
        rootPane.addEventHandler(DragEvent.DRAG_OVER, e -> {
            if (e.getDragboard() != null && e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                if (!rootPane.getStyleClass().contains("drag-over")) {
                    rootPane.getStyleClass().add("drag-over");
                }
            }
            e.consume();
        });
        rootPane.addEventHandler(DragEvent.DRAG_EXITED, e -> {
            rootPane.getStyleClass().remove("drag-over");
            e.consume();
        });
        rootPane.addEventHandler(DragEvent.DRAG_DROPPED, e -> {
            rootPane.getStyleClass().remove("drag-over");
            List<File> files = e.getDragboard() != null ? e.getDragboard().getFiles() : List.of();
            IgnoreRules.AddMode mode = currentMode(dropModeGroup);
            int added = 0;
            for (File file : files) {
                for (String entry : IgnoreRules.entriesForFile(file, mode)) {
                    added += addUnique(entry);
                }
            }
            e.setDropCompleted(added > 0);
            e.consume();
            if (added > 0) {
                if (treeRoot != null) buildIgnoreTree(treeRoot);
            } else if (!files.isEmpty()) {
                showWarn(mode == IgnoreRules.AddMode.EXTENSION
                        ? "В перетащенных элементах нет файлов с расширениями\n"
                          + "(или они уже в списке)."
                        : "Такие записи уже есть в списке.");
            }
        });
    }

    private IgnoreRules.AddMode currentMode(ToggleGroup group) {
        if (group == null || group.getSelectedToggle() == null) {
            return IgnoreRules.AddMode.SMART;
        }
        try {
            return IgnoreRules.AddMode.valueOf(String.valueOf(group.getSelectedToggle().getUserData()));
        } catch (IllegalArgumentException | NullPointerException e) {
            return IgnoreRules.AddMode.SMART;
        }
    }

    // ---------- Сохранение ----------

    @FXML
    void saveHandle(ActionEvent event) {
        // Пустой список тоже можно сохранить — иначе очистить игнор-лист невозможно.
        try {
            IgnoreConfigStore.saveEntries(configFile, ignoreData);
            if (mainController != null) mainController.refreshTree();
            if (saveBtn.getScene() != null) {
                ((Stage) saveBtn.getScene().getWindow()).close();
            }
        } catch (Exception e) {
            showError("Не удалось сохранить:\n" + e.getMessage());
        }
    }

    private void loadConfig() {
        if (!configFile.isFile()) return;
        try {
            for (String entry : IgnoreConfigStore.loadEntries(configFile)) {
                addUnique(entry);
            }
        } catch (Exception e) {
            showError("Не удалось прочитать конфиг игнорирования:\n" + e.getMessage());
        } finally {
            updateRules();
        }
    }

    // ---------- Дерево проекта ----------

    @FXML
    void chooseRootForTree(ActionEvent event) {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Выберите папку проекта");
        if (mainController != null) {
            File root = mainController.getSelectedRoot();
            if (root != null && root.exists()) dc.setInitialDirectory(root);
        }
        File chosen = dc.showDialog(chooseRootBtn.getScene().getWindow());
        if (chosen != null) {
            treeRoot = chosen;
            buildIgnoreTree(chosen);
            treeStatusLabel.setText("Папка: " + chosen.getAbsolutePath());
        }
    }

    public void tryAutoLoadTree() {
        if (mainController != null) {
            File root = mainController.getSelectedRoot();
            if (root != null && root.exists()) {
                treeRoot = root;
                buildIgnoreTree(root);
                treeStatusLabel.setText("Папка: " + root.getAbsolutePath());
            }
        }
    }

    private void buildIgnoreTree(File folder) {
        CheckBoxTreeItem<File> root = buildTreeItem(folder);
        root.setExpanded(true);
        ignoreTreeView.setRoot(root);
        ignoreTreeView.setCellFactory(tv -> new CheckBoxTreeCell<>() {
            @Override
            public void updateItem(File item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); setContextMenu(null); return; }
                String name = item.getName();
                if (isAlreadyIgnored(item)) {
                    setStyle("-fx-text-fill: #666688; -fx-font-style: italic;");
                    setText(name + "  ✓");
                } else {
                    setStyle("");
                    setText(name);
                }
                setContextMenu(buildTreeContextMenu(item));
            }
        });
    }

    /** Быстрые действия по правому клику: конкретные файлы папки, её имя или расширение — без галочек. */
    private ContextMenu buildTreeContextMenu(File file) {
        ContextMenu menu = new ContextMenu();
        String name = file.getName();

        if (file.isDirectory()) {
            MenuItem byFiles = new MenuItem("Игнорировать папку «" + name + "» с файлами внутри");
            byFiles.setOnAction(e -> {
                List<String> entries = IgnoreRules.entriesForFile(
                        file, IgnoreRules.AddMode.SMART, treeRoot);
                if (entries.isEmpty()) {
                    showWarn("В папке «" + name + "» нет файлов.");
                } else {
                    addFromTreeEntries(entries);
                }
            });
            menu.getItems().add(byFiles);

            MenuItem byFolder = new MenuItem("Игнорировать только эту папку «" + name + "»");
            byFolder.setOnAction(e -> addFromTreeEntries(
                    IgnoreRules.entriesForFile(file, IgnoreRules.AddMode.FOLDER_PATH, treeRoot)));
            menu.getItems().add(byFolder);
        }

        MenuItem byName = new MenuItem(file.isDirectory()
                ? "Игнорировать все папки «" + name + "»"
                : "Игнорировать «" + name + "»");
        byName.setOnAction(e -> addFromTreeEntry(name));
        menu.getItems().add(byName);

        if (file.isFile()) {
            for (String ext : IgnoreRules.entriesForFile(file, IgnoreRules.AddMode.EXTENSION)) {
                MenuItem byExt = new MenuItem("Игнорировать расширение ." + ext);
                byExt.setOnAction(e -> addFromTreeEntry(ext));
                menu.getItems().add(byExt);
            }
        }
        return menu;
    }

    private void addFromTreeEntry(String entry) {
        addFromTreeEntries(List.of(entry));
    }

    private void addFromTreeEntries(java.util.Collection<String> entries) {
        int added = 0;
        for (String entry : entries) {
            added += addUnique(entry);
        }
        if (added > 0 && treeRoot != null) {
            buildIgnoreTree(treeRoot);
        }
    }

    private boolean isAlreadyIgnored(File f) {
        return rules.matches(f);
    }

    private CheckBoxTreeItem<File> buildTreeItem(File file) {
        CheckBoxTreeItem<File> item = new CheckBoxTreeItem<>(file);
        item.setSelected(false);
        item.setIndependent(false);
        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            File[] children;
            try {
                children = file.listFiles();
            } catch (SecurityException e) {
                children = null;
            }
            if (children != null) {
                Arrays.sort(children, (a, b) -> {
                    if (a.isDirectory() && !b.isDirectory()) return -1;
                    if (!a.isDirectory() && b.isDirectory()) return 1;
                    return a.getName().compareToIgnoreCase(b.getName());
                });
                for (File child : children) item.getChildren().add(buildTreeItem(child));
            }
        }
        return item;
    }

    @FXML
    void addSelectedFromTree(ActionEvent event) {
        if (ignoreTreeView.getRoot() == null) {
            showWarn("Сначала выберите папку проекта.");
            return;
        }
        int added = collectCheckedItems((CheckBoxTreeItem<File>) ignoreTreeView.getRoot());
        if (added == 0) {
            showWarn("Не отмечено ни одного элемента.");
        } else if (treeRoot != null) {
            buildIgnoreTree(treeRoot);
        }
    }

    private int collectCheckedItems(CheckBoxTreeItem<File> item) {
        int added = 0;
        if (item.isSelected()) {
            File f = item.getValue();
            for (String entry : IgnoreRules.entriesForFile(f, currentMode(treeModeGroup), treeRoot)) {
                added += addUnique(entry);
            }
            item.setSelected(false);

            // Отмеченная папка: потомки тоже отмечены, но идти вглубь не надо,
            // иначе в игнор попадут все расширения содержимого. Исключение —
            // режим «только расширения»: у папки их нет, собираем расширения из файлов внутри.
            boolean descend = f.isDirectory()
                    && currentMode(treeModeGroup) == IgnoreRules.AddMode.EXTENSION;
            if (!descend) return added;
        }
        for (TreeItem<File> child : item.getChildren()) {
            added += collectCheckedItems((CheckBoxTreeItem<File>) child);
        }
        return added;
    }

    // ---------- Общее ----------

    private int addUnique(String value) {
        String normalized = (value != null && (value.contains("/") || value.contains("\\")))
                ? IgnoreRules.normalizePath(value)
                : IgnoreRules.normalize(value);
        if (normalized.isEmpty() || ignoreData.contains(normalized)) return 0;
        ignoreData.add(normalized);
        return 1;
    }

    private void updateRules() {
        rules = IgnoreRules.fromEntries(ignoreData);
    }

    private void showWarn(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.setTitle("Предупреждение"); a.setHeaderText(null); a.setContentText(msg);
        a.showAndWait();
    }

    private void showError(String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("Ошибка"); a.setHeaderText(null); a.setContentText(msg);
        a.showAndWait();
    }
}
