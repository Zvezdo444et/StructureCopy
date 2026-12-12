# StructureCopy

**English** | [Русский](README.ru.md)

![Java](https://img.shields.io/badge/Java-23-orange?style=flat-square)
![JavaFX](https://img.shields.io/badge/JavaFX-17.0.21-blue?style=flat-square)
![License](https://img.shields.io/github/license/Zvezdo444et/StructureCopy?style=flat-square)

A JavaFX desktop utility for working with project folders: it shows a folder tree with checkboxes, concatenates the selected files into one text file, and exports the selected directory hierarchy as text. There is an ignore list for junk files and one-click templates for common project layouts.

## Features

- **Directory tree:** browse any project folder with interactive checkboxes.
- **Concatenation:** merge the contents of the selected files into a single text file.
- **Structure export:** a plain-text tree of the selected hierarchy.
- **Architecture templates:** one-click extraction for common layouts (MVVM, MVC, Clean Arch, Unity, Telegram bots, Minecraft plugins, etc.).
- **Ignore list:** exclude files, folders or extensions (`.git`, `target`, `node_modules`, `.exe`, ...) from a dedicated settings panel.
- **Recent projects:** the last 10 opened directories are kept in the "Открыть последнее" menu.
- **Background processing:** large trees are built in background tasks with a progress bar, so the UI does not freeze.
- **Dark UI** on JavaFX/CSS with ControlsFX components.
- **Export path:** a custom folder for templates, or the desktop by default.

Note: the ignore rules and settings live in `%APPDATA%\StructureCopy\settings` (`ignore_config.xml`, `recent_folders.txt`, `export_path.txt`); older settings stored next to the exe are moved automatically. This also works when the app is installed into Program Files.

## Main actions

| Action | Description |
| :--- | :--- |
| `Выбрать папку` | Load a project directory into the interactive tree view |
| `Конвертировать` | Merge selected files' contents into a single `.txt` file |
| `Получить структуру` | Export the selected directory hierarchy as a text tree |
| `Выбрать (Menu)` | Run pre-configured templates to extract specific architectural layers |
| `Настройки` | Open the configuration panel to manage ignored files/extensions |
| `Открыть последнее` | Quickly reopen a recently accessed project from the history |

## Project structure

- `controllers/` — application logic (`CopyController`, `SettingsController`, `StructureCopyApp`)
- `util/` — ignore rules, config storage, settings paths (`IgnoreRules`, `IgnoreConfigStore`, `AppPaths`)
- `ui/` — FXML layouts and CSS styles
- `images/` — UI assets (app icon, settings button)
- `src/test/` — unit tests for ignore rules and the config store
- User settings: `%APPDATA%\StructureCopy\settings\`

Stack: Java 23 · JavaFX 17.0.21 · Maven · ControlsFX · Ikonli & BootstrapFX · XML DOM parsing for the ignore config

## Installation and usage

**Installer:** download `StructureCopy_Setup.exe` from the [releases](https://github.com/Zvezdo444et/StructureCopy/releases) and run it. The installer is signed (publisher Zvezdo444et); on a new PC Windows SmartScreen may warn about it — that's normal for a self-signed certificate, click "More info → Run anyway".

**From source:**

```bash
git clone https://github.com/Zvezdo444et/StructureCopy.git
cd StructureCopy
mvn clean package
mvn javafx:run
```

Or run the `StructureCopyApp` main class from your IDE.

## License

MIT — see [LICENSE](LICENSE).
