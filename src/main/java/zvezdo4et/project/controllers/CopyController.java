package zvezdo4et.project.controllers;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTreeCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import javafx.scene.paint.Color;
import zvezdo4et.project.util.AppPaths;
import zvezdo4et.project.util.IgnoreConfigStore;
import zvezdo4et.project.util.IgnoreRules;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.*;

public class CopyController {
    private IgnoreRules ignoreRules = IgnoreRules.empty();
    private File selectedRoot;

    private final File recentFilesConfig = new File(AppPaths.settingsDir(), "recent_folders.txt");
    private final LinkedHashSet<String> recentFolders = new LinkedHashSet<>();
    private File exportDirectory;

    public File getSelectedRoot() {
        return selectedRoot;
    }

    private void showErrorMessage(String text) {
        showMessage(text, Color.RED);
    }

    private void showInfoMessage(String text) {
        showMessage(text, Color.web("#00e676"));
    }

    private void showMessage(String text, Color color) {
        if (errorLabel == null) {
            System.err.println(text);
            return;
        }
        errorLabel.setTextFill(color);
        errorLabel.setText(text);
        errorLabel.setVisible(true);

        PauseTransition delay = new PauseTransition(Duration.seconds(5));
        delay.setOnFinished(e -> errorLabel.setVisible(false));
        delay.play();
    }

    /** Все файлы настроек лежат в этой папке; она должна существовать до любой записи. */
    private File settingsDir() {
        return AppPaths.settingsDir();
    }

    private Window getWindow() {
        return selectBtn != null && selectBtn.getScene() != null
                ? selectBtn.getScene().getWindow() : null;
    }

    private File getDesktopPath() {
        String userHome = System.getProperty("user.home");
        File desktop = new File(userHome, "Desktop");
        return desktop.isDirectory() ? desktop : new File(".");
    }

    private void loadExportPath() {
        File file = new File(settingsDir(), "export_path.txt");
        if (!file.isFile()) return;
        try {
            String path = Files.readString(file.toPath()).trim();
            if (!path.isEmpty()) {
                File dir = new File(path);
                if (dir.isDirectory()) {
                    exportDirectory = dir;
                }
            }
        } catch (Exception e) {
            showErrorMessage("Не удалось прочитать путь экспорта: " + e.getMessage());
        }
    }

    private void saveExportPath(File dir) {
        try {
            Files.writeString(new File(settingsDir(), "export_path.txt").toPath(),
                    dir.getAbsolutePath());
        } catch (Exception e) {
            showErrorMessage("Не удалось сохранить путь экспорта: " + e.getMessage());
        }
    }

    @FXML
    private void chooseExportPath() {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Выберите папку для сохранения");
        File choice = dc.showDialog(getWindow());
        if (choice != null) {
            exportDirectory = choice;
            saveExportPath(choice);
        }
    }

    private File getSaveDirectory() {
        if (exportDirectory != null && exportDirectory.isDirectory()) {
            return exportDirectory;
        }
        return getDesktopPath();
    }

    /** Бинарные файлы нельзя склеивать как текст: в результате получится мусор. */
    private boolean isBinary(File file) {
        if (!file.isFile()) return false;
        try {
            byte[] head = new byte[(int) Math.min(8192, file.length())];
            try (java.io.InputStream in = Files.newInputStream(file.toPath())) {
                int read = in.readNBytes(head, 0, head.length);
                for (int i = 0; i < read; i++) {
                    if (head[i] == 0) return true;
                }
            }
        } catch (Exception ignored) {
            // Чтение всё равно будет повторено basic-методом, ошибка покажется там.
        }
        return false;
    }

    @FXML
    private Button convertBtn;

    @FXML
    private Label errorLabel;

    @FXML
    private ImageView settingsView;

    @FXML
    private Button structureBtn;

    @FXML
    private Button selectBtn;

    @FXML
    private ProgressBar progressBar;

    @FXML
    private TreeView<File> folderTree;

    @FXML
    private Menu templateMenu;

    @FXML
    private Menu lastOpenMenu;

    @FXML
    private void closeApp() {
        javafx.application.Platform.exit();
    }

    private void loadIgnoreList() {
        File configFile = new File(settingsDir(), "ignore_config.xml");
        if (!configFile.isFile()) {
            createDefaultIgnoreConfig(configFile);
        }
        try {
            ignoreRules = IgnoreRules.fromFile(configFile);
        } catch (Exception e) {
            ignoreRules = IgnoreRules.empty();
            showErrorMessage("Ошибка чтения конфига игнорирования: " + e.getMessage());
        }
    }

    public void refreshTree() {
        loadIgnoreList();
        if (selectedRoot != null) {
            setupDirectory(selectedRoot);
        }
    }

    private void loadRecentFolders() {
        if (!recentFilesConfig.isFile()) return;
        try {
            for (String line : Files.readAllLines(recentFilesConfig.toPath())) {
                String path = line.trim();
                if (!path.isEmpty() && recentFolders.size() < 10) {
                    recentFolders.add(path);
                }
            }
            renderRecentMenu();
        } catch (Exception e) {
            showErrorMessage("Не удалось прочитать историю папок: " + e.getMessage());
        }
    }

    private void addToRecent(File folder) {
        String path = folder.getAbsolutePath();
        List<String> list = new ArrayList<>(recentFolders);
        list.remove(path);
        list.add(0, path);
        if (list.size() > 10) {
            list = list.subList(0, 10);
        }
        recentFolders.clear();
        recentFolders.addAll(list);
        saveRecentToFile();
        renderRecentMenu();
    }

    private void saveRecentToFile() {
        try {
            Files.write(new File(settingsDir(), "recent_folders.txt").toPath(), recentFolders);
        } catch (Exception e) {
            showErrorMessage("Не удалось сохранить историю папок: " + e.getMessage());
        }
    }

    private void renderRecentMenu() {
        if (lastOpenMenu == null) return;
        lastOpenMenu.getItems().clear();

        if (recentFolders.isEmpty()) {
            MenuItem emptyItem = new MenuItem("Пусто");
            emptyItem.setDisable(true);
            lastOpenMenu.getItems().add(emptyItem);
            return;
        }

        for (String path : recentFolders) {
            MenuItem item = new MenuItem(path);
            item.setOnAction(e -> {
                File folder = new File(path);
                if (folder.exists()) {
                    setupDirectory(folder);
                    addToRecent(folder);
                } else {
                    showErrorMessage("Путь не найден: " + path);
                }
            });
            lastOpenMenu.getItems().add(item);
        }

        lastOpenMenu.getItems().add(new SeparatorMenuItem());
        MenuItem clearItem = new MenuItem("Очистить меню");
        clearItem.setStyle("-fx-text-fill: red;");
        clearItem.setOnAction(e -> {
            recentFolders.clear();
            saveRecentToFile();
            renderRecentMenu();
        });
        lastOpenMenu.getItems().add(clearItem);
    }

    private void createDefaultIgnoreConfig(File file) {
        String defaultConfig =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                        "<ignore>\n" +
                        "    <item>.vs</item>\n" +
                        "    <item>vscode</item>\n" +
                        "    <item>git</item>\n" +
                        "    <item>.git</item>\n" +
                        "    <item>.gitignore</item>\n" +
                        "    <item>.gitattributes</item>\n" +
                        "    <item>.idea</item>\n" +
                        "    <item>.mvn</item>\n" +
                        "    <item>mvnw</item>\n" +
                        "    <item>mvnw.cmd</item>\n" +
                        "    <item>target</item>\n" +
                        "    <item>bin</item>\n" +
                        "    <item>Debug</item>\n" +
                        "    <item>obj</item>\n" +
                        "    <item>README.md</item>\n" +
                        "    <item>.gradle</item>\n" +
                        "    <item>run</item>\n" +
                        "    <item>build</item>\n" +
                        "    <item>exe</item>\n" +
                        "</ignore>";
        try {
            Files.writeString(file.toPath(), defaultConfig);
        } catch (Exception e) {
            showErrorMessage("Не удалось создать конфиг игнорирования: " + e.getMessage());
        }
    }

    @FXML
    void onDirectoryChooser(ActionEvent event) {
        loadIgnoreList();
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Выберите папку проекта");
        File choice = dc.showDialog(getWindow());
        if (choice != null) {
            setupDirectory(choice);
            addToRecent(choice);
        }
    }

    private void setupDirectory(File folder) {
        selectedRoot = folder;
        loadIgnoreList();

        CheckBoxTreeItem<File> rootItem = createTreeItem(folder, false);
        rootItem.setExpanded(true);
        folderTree.setRoot(rootItem);

        folderTree.setCellFactory(tv -> new CheckBoxTreeCell<>() {
            @Override
            public void updateItem(File item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setStyle(""); setContextMenu(null); return; }
                setText(item.getName());
                CheckBoxTreeItem<File> treeItem = (CheckBoxTreeItem<File>) getTreeItem();
                if (treeItem != null && treeItem.isIndependent()) {
                    setStyle("-fx-text-fill: #666688; -fx-font-style: italic;");
                } else {
                    setStyle("");
                }
                setContextMenu(buildIgnoreContextMenu(item));
            }
        });

        if (templateMenu != null) {
            templateMenu.setDisable(false);
        }
    }

    private CheckBoxTreeItem<File> createTreeItem(File file, boolean ignored) {
        CheckBoxTreeItem<File> item = new CheckBoxTreeItem<>(file) {
            @Override
            public String toString() {
                return getValue().getName();
            }
        };

        item.setSelected(false);
        item.setIndependent(ignored);

        if (ignored) {
            item.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
                if (isSelected) item.setSelected(false);
            });
        }

        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            File[] files;
            try {
                files = file.listFiles();
            } catch (SecurityException e) {
                files = null;
                showErrorMessage("Нет доступа к папке: " + file.getAbsolutePath());
            }
            if (files != null) {
                Arrays.sort(files, (a, b) -> {
                    if (a.isDirectory() && !b.isDirectory()) return -1;
                    if (!a.isDirectory() && b.isDirectory()) return 1;
                    return a.getName().compareToIgnoreCase(b.getName());
                });
                for (File child : files) {
                    boolean childIgnored = ignored || shouldIgnore(child);
                    item.getChildren().add(createTreeItem(child, childIgnored));
                }
            }
        }
        return item;
    }

    private boolean shouldIgnore(File file) {
        // Корень проекта показываем всегда, даже если его имя совпало с правилом.
        if (file == null || file.equals(selectedRoot)) return false;
        return ignoreRules.matches(file);
    }

    /** Контекстное меню ячейки дерева: быстрый игнор элемента, файлов папки или расширения без окна настроек. */
    private ContextMenu buildIgnoreContextMenu(File file) {
        ContextMenu menu = new ContextMenu();
        String name = file.getName();

        if (file.isDirectory()) {
            MenuItem byFiles = new MenuItem("Игнорировать папку «" + name + "» с файлами внутри");
            byFiles.setOnAction(e -> {
                List<String> entries = IgnoreRules.entriesForFile(
                        file, IgnoreRules.AddMode.SMART, selectedRoot);
                if (entries.isEmpty()) {
                    showInfoMessage("В папке «" + name + "» нет файлов");
                } else {
                    quickIgnoreEntries(entries, "папку «" + name + "» с файлами (" + entries.size() + " шт.)");
                }
            });
            menu.getItems().add(byFiles);

            MenuItem byFolder = new MenuItem("Игнорировать только эту папку «" + name + "»");
            byFolder.setOnAction(e -> {
                List<String> entries = IgnoreRules.entriesForFile(
                        file, IgnoreRules.AddMode.FOLDER_PATH, selectedRoot);
                if (entries.isEmpty()) {
                    showInfoMessage("Некуда добавить папку «" + name + "»");
                } else {
                    quickIgnoreEntries(entries, "только папку «" + name + "»");
                }
            });
            menu.getItems().add(byFolder);
        }

        MenuItem byName = new MenuItem(file.isDirectory()
                ? "Игнорировать все папки «" + name + "»"
                : "Игнорировать «" + name + "»");
        byName.setOnAction(e -> quickIgnoreEntries(List.of(name), "«" + name + "»"));
        menu.getItems().add(byName);

        if (file.isFile()) {
            for (String ext : IgnoreRules.entriesForFile(file, IgnoreRules.AddMode.EXTENSION)) {
                MenuItem byExt = new MenuItem("Игнорировать расширение ." + ext);
                byExt.setOnAction(e -> quickIgnoreEntries(List.of(ext), "расширение ." + ext));
                menu.getItems().add(byExt);
            }
        }
        return menu;
    }

    /** Сразу пишет запись в конфиг и перестраивает дерево; отмеченные галочки при этом сбрасываются. */
    private void quickIgnoreEntries(java.util.Collection<String> entries, String what) {
        try {
            int added = IgnoreConfigStore.addEntries(
                    new File(settingsDir(), "ignore_config.xml"), entries);
            if (added > 0) {
                refreshTree();
                showInfoMessage("Добавлено в игнор: " + what);
            } else {
                showInfoMessage("Уже в списке игнорирования: " + what);
            }
        } catch (Exception e) {
            showErrorMessage("Не удалось добавить в игнор: " + e.getMessage());
        }
    }

    private void openFile(File file) {
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file);
            } else {
                showErrorMessage("Система не поддерживает открытие файлов");
            }
        } catch (Exception e) {
            showErrorMessage("Не удалось открыть файл: " + e.getMessage());
        }
    }

    @FXML
    void onConvert(ActionEvent event) {
        errorLabel.setVisible(false);

        if (folderTree.getRoot() == null) {
            showErrorMessage("Вы не выбрали папку проекта!");
            return;
        }

        List<File> selectedFiles = new ArrayList<>();
        collectSelectedFiles((CheckBoxTreeItem<File>) folderTree.getRoot(), selectedFiles);

        if (selectedFiles.isEmpty()) {
            showErrorMessage("Вы не выбрали ни одного файла (галочки)!");
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Сохранить результат");
        fc.setInitialDirectory(getDesktopPath());
        fc.setInitialFileName("Code.txt");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Текстовые файлы (*.txt)", "*.txt"));
        File saveFile = fc.showSaveDialog(getWindow());

        if (saveFile == null) return;

        progressBar.setProgress(0);
        progressBar.setVisible(true);
        convertBtn.setDisable(true);
        structureBtn.setDisable(true);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                StringBuilder allContent = new StringBuilder();
                int total = selectedFiles.size();

                for (int i = 0; i < total; i++) {
                    File f = selectedFiles.get(i);
                    if (f.isFile()) {
                        allContent.append("=== ").append(f.getName()).append(" ===\n");
                        try {
                            if (isBinary(f)) {
                                allContent.append("[Пропущен бинарный файл]\n\n");
                            } else {
                                allContent.append(Files.readString(f.toPath())).append("\n\n");
                            }
                        } catch (Exception ex) {
                            allContent.append("[Ошибка чтения: ")
                                    .append(ex.getClass().getSimpleName())
                                    .append(" — ").append(ex.getMessage()).append("]\n\n");
                        }
                    }
                    updateProgress(i + 1, total);
                }
                Files.writeString(saveFile.toPath(), allContent.toString());
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            finishProgress();
            Platform.runLater(() -> openFile(saveFile));
        });

        task.setOnFailed(e -> {
            finishProgress();
            Throwable error = task.getException();
            showErrorMessage("Ошибка при конвертации: "
                    + (error == null ? "неизвестная ошибка" : error.getMessage()));
        });

        progressBar.progressProperty().bind(task.progressProperty());

        Thread thread = new Thread(task, "structure-copy-convert");
        thread.setDaemon(true);
        thread.start();
    }

    /** Возвращает кнопки и прогресс-бар в исходное состояние после фоновой задачи. */
    private void finishProgress() {
        progressBar.progressProperty().unbind();
        progressBar.setProgress(0);
        progressBar.setVisible(false);
        convertBtn.setDisable(false);
        structureBtn.setDisable(false);
    }

    private void collectSelectedFiles(CheckBoxTreeItem<File> item, List<File> list) {
        if (item == null || shouldIgnore(item.getValue())) return;
        if (item.isSelected() || item.isIndeterminate()) {
            File file = item.getValue();
            if (file.isFile() && item.isSelected() && Files.isReadable(file.toPath())) {
                list.add(file);
            }
            for (TreeItem<File> child : item.getChildren()) {
                collectSelectedFiles((CheckBoxTreeItem<File>) child, list);
            }
        }
    }

    @FXML
    void onExportStructure(ActionEvent event) {
        if (folderTree.getRoot() == null) {
            showErrorMessage("Вы не выбрали папку проекта!");
            return;
        }

        List<File> selectedFiles = new ArrayList<>();
        collectSelectedFiles((CheckBoxTreeItem<File>) folderTree.getRoot(), selectedFiles);

        if (selectedFiles.isEmpty()) {
            showErrorMessage("Вы не выбрали ни одного файла (галочки)!");
            return;
        }

        FileChooser fc = new FileChooser();
        fc.setTitle("Сохранить результат");
        fc.setInitialDirectory(getDesktopPath());
        fc.setInitialFileName("project_layout.txt");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Текстовые файлы (*.txt)", "*.txt"));
        File saveFile = fc.showSaveDialog(getWindow());

        if (saveFile == null) return;

        try {
            StringBuilder structure = new StringBuilder();
            generateStructureText((CheckBoxTreeItem<File>) folderTree.getRoot(), 0, structure);
            Files.writeString(saveFile.toPath(), structure.toString());
            openFile(saveFile);
        } catch (Exception e) {
            showErrorMessage("Не удалось сохранить структуру: " + e.getMessage());
        }
    }

    private void generateStructureText(CheckBoxTreeItem<File> item, int depth, StringBuilder sb) {
        if (item == null || shouldIgnore(item.getValue())) return;
        if (!item.isSelected() && !item.isIndeterminate()) return;

        sb.append("  ".repeat(depth));
        String prefix = item.getValue().isDirectory() ? "[DIR] " : "|-- ";
        sb.append(prefix).append(item.getValue().getName()).append("\n");

        for (TreeItem<File> child : item.getChildren()) {
            generateStructureText((CheckBoxTreeItem<File>) child, depth + 1, sb);
        }
    }

    @FXML
    private void handleImageClick(javafx.scene.input.MouseEvent event) {
        openSettings();
    }

    @FXML
    private void openSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/zvezdo4et/project/ui/Settings.fxml"));
            Parent root = loader.load();

            SettingsController settingsController = loader.getController();
            settingsController.setMainController(this);
            settingsController.tryAutoLoadTree();

            Stage settingsStage = new Stage();
            settingsStage.setTitle("Настройка конфига");
            if (settingsView.getScene() != null) {
                settingsStage.initOwner(settingsView.getScene().getWindow());
            }
            settingsStage.initModality(javafx.stage.Modality.APPLICATION_MODAL);

            var iconStream = getClass().getResourceAsStream("/zvezdo4et/project/images/icon.png");
            if (iconStream != null) {
                settingsStage.getIcons().add(new Image(iconStream));
            }

            settingsStage.setScene(new Scene(root));
            settingsStage.setResizable(false);
            settingsStage.showAndWait();
        } catch (Exception e) {
            showErrorMessage("Не удалось открыть настройки: " + e.getMessage());
        }
    }

    private void runTemplate(List<String> targetFolders) {
        if (selectedRoot == null) return;
        List<String> folders = List.copyOf(targetFolders);

        progressBar.setProgress(0);
        progressBar.setVisible(true);
        convertBtn.setDisable(true);
        structureBtn.setDisable(true);

        Task<Void> templateTask = new Task<>() {
            @Override
            protected Void call() {
                int done = 0;
                for (String folderName : folders) {
                    File targetDir = findFolder(selectedRoot, folderName);
                    if (targetDir != null && targetDir.isDirectory()) {
                        List<File> filesInFolder = new ArrayList<>();
                        collectFilesRecursive(targetDir, filesInFolder);

                        if (!filesInFolder.isEmpty()) {
                            StringBuilder content = new StringBuilder();
                            for (File f : filesInFolder) {
                                content.append("=== ").append(f.getName()).append(" ===\n");
                                try {
                                    if (isBinary(f)) {
                                        content.append("[Пропущен бинарный файл]\n\n");
                                    } else {
                                        content.append(Files.readString(f.toPath())).append("\n\n");
                                    }
                                } catch (Exception ex) {
                                    content.append("[Ошибка чтения: ")
                                            .append(ex.getClass().getSimpleName())
                                            .append(" — ").append(ex.getMessage()).append("]\n\n");
                                }
                            }

                            File outputFile = new File(getSaveDirectory(), folderName + "_Code.txt");
                            try {
                                Files.writeString(outputFile.toPath(), content.toString());
                                File saved = outputFile;
                                Platform.runLater(() -> openFile(saved));
                            } catch (Exception ex) {
                                File failed = outputFile;
                                Platform.runLater(() -> showErrorMessage(
                                        "Не удалось записать " + failed.getName() + ": " + ex.getMessage()));
                            }
                        }
                    }
                    updateProgress(++done, folders.size());
                }
                return null;
            }

            @Override
            protected void succeeded() {
                finishProgress();
            }

            @Override
            protected void failed() {
                finishProgress();
                Throwable error = getException();
                showErrorMessage("Ошибка при выполнении шаблона: "
                        + (error == null ? "неизвестная ошибка" : error.getMessage()));
            }
        };

        Thread thread = new Thread(templateTask, "structure-copy-template");
        thread.setDaemon(true);
        thread.start();
    }

    private File findFolder(File root, String name) {
        if (root.getName().equalsIgnoreCase(name)) return root;
        if (Files.isSymbolicLink(root.toPath())) return null;
        File[] children;
        try {
            children = root.listFiles();
        } catch (SecurityException e) {
            children = null;
        }
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    File found = findFolder(child, name);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private void collectFilesRecursive(File folder, List<File> result) {
        if (Files.isSymbolicLink(folder.toPath())) return;
        File[] files;
        try {
            files = folder.listFiles();
        } catch (SecurityException e) {
            Platform.runLater(() -> showErrorMessage("Нет доступа к папке: " + folder.getAbsolutePath()));
            return;
        }
        if (files == null) return;
        for (File f : files) {
            if (ignoreRules.matches(f)) continue;
            if (f.isFile() && Files.isReadable(f.toPath())) {
                result.add(f);
            } else if (f.isDirectory()) {
                collectFilesRecursive(f, result);
            }
        }
    }

    @FXML
    void handleMVVM(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Model", "Models", "View", "Views", "ViewModel", "ViewModels", "Services", "Data", "Repositories"));
    }

    @FXML
    void handleMVC(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Model", "Models", "View", "Views", "Controller", "Controllers", "Service", "Services", "Data"));
    }

    @FXML
    void handleMVP(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Models", "Model", "Views", "View", "Presenters", "Presenter"));
    }

    @FXML
    void handleCleanArch(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Domain", "Application", "Infrastructure", "Presentation", "WebUI"));
    }

    @FXML
    void handleWebAPI(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Controllers", "Controller", "DTO", "DTOs", "Entity", "Entities", "Data", "Configuration", "Middleware"));
    }

    @FXML
    void handleUnity(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Scripts", "Prefabs", "Scenes", "Materials", "Editor", "Resources"));
    }

    @FXML
    void handleTG(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Config", "Configs", "Model", "Models", "Service", "Services"));
    }

    @FXML
    void handlePlugin(ActionEvent event) {
        runTemplate(List.of("Exception", "Exceptions", "Commands", "Command", "Items", "Item", "Listeners", "Listener", "Managers", "Manager", "ui"));
    }

    @FXML
    void handleANY(ActionEvent event) {
        runTemplate(List.of(
                "Aggregates", "Animations", "Animation",
                "Application", "Assets", "Audio", "Auth",
                "client", "Command", "Commands",
                "Config", "Configs",
                "Configuration", "Constants",
                "Controller", "Controllers",
                "Data", "Docs", "Domain",
                "DTO", "DTOs", "Editor",
                "Entities", "Entity", "Enum", "Enums",
                "Event", "Events", "Exception", "Exceptions",
                "Filters", "Gizmos", "Handler", "Handlers", "Helper", "Helpers",
                "Infrastructure", "init", "Item", "Items",
                "Listener", "Listeners",
                "Manager", "Managers", "Mappings", "Materials",
                "Middleware", "Mocks",
                "Model", "Models", "Persistence",
                "Prefabs", "Presentation",
                "Presenter", "Presenters", "Profiles",
                "Queries", "Query",
                "Repositories", "Resources", "Scenes", "Scripts",
                "Service", "Services", "Shader", "Shaders", "Shared", "Sounds",
                "Strategy", "StreamingAssets",
                "Tests", "Texture", "Textures",
                "ui", "UseCase", "UseCases", "util",
                "Validator", "Validators", "ValueObjects",
                "View", "Views",
                "ViewModel", "ViewModels",
                "WebUI"
        ));
    }

    @FXML
    public void initialize() {
        loadIgnoreList();
        loadExportPath();
        loadRecentFolders();
        try (var icon = getClass().getResourceAsStream("/zvezdo4et/project/images/settings.png")) {
            if (icon != null) {
                settingsView.setImage(new Image(icon));
            } else {
                showErrorMessage("Иконка настроек не найдена в ресурсах");
            }
        } catch (IOException e) {
            showErrorMessage("Не удалось загрузить иконку настроек: " + e.getMessage());
        }
    }
}