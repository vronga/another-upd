# MC_unnAllinOneMode_hackk

Клиентский Fabric-мод для Minecraft 26.2.

## Сборка через GitHub Actions (основной способ)

Проект рассчитан на сборку в GitHub Actions с Java 25 и Gradle 9.5.1. Локально устанавливать Java и Gradle для получения JAR не требуется.

### 1. Создай репозиторий GitHub

Создай пустой репозиторий на GitHub.

### 2. Загрузи файлы проекта в корень репозитория

Распакуй архив и загрузи **содержимое папки проекта**, а не саму папку целиком. В корне репозитория должны сразу находиться:

```text
.github/
  workflows/
    build.yml
src/
build.gradle
gradle.properties
settings.gradle
README.md
```

Критически важно: путь workflow должен быть именно `.github/workflows/build.yml` от корня репозитория. Не должно получиться `MC_unnAllinOneMode_hackk/.github/workflows/build.yml`.

Если GitHub Web не загрузил скрытую папку `.github`, создай workflow вручную:

1. В репозитории нажми **Add file → Create new file**.
2. В поле имени файла укажи `.github/workflows/build.yml`.
3. Вставь YAML из раздела ниже и нажми **Commit changes**.

### 3. Workflow для GitHub Actions

Содержимое файла `.github/workflows/build.yml`:

```yaml
name: build
on: [push, workflow_dispatch]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '25' }
      - uses: gradle/actions/setup-gradle@v4
        with: { gradle-version: '9.5.1' }
      - run: gradle wrapper --gradle-version 9.5.1
      - run: ./gradlew build --stacktrace
      - uses: actions/upload-artifact@v4
        with: { name: MC_unnAllinOneMode_hackk, path: build/libs/*.jar }
```

### 4. Запусти сборку и скачай JAR

1. Открой вкладку **Actions** репозитория.
2. Выбери workflow **build**.
3. Нажми **Run workflow**. Также workflow запускается автоматически после `push`.
4. Открой завершившийся запуск со статусом зелёной галочки.
5. Внизу страницы в секции **Artifacts** скачай `MC_unnAllinOneMode_hackk`.
6. Распакуй скачанный ZIP-артефакт. Внутри будет файл `.jar` из `build/libs/`.

Если сборка упала, открой job `build` и посмотри последний красный шаг. Полный лог ошибки можно прислать для исправления.

## Версии и зависимости

- Minecraft: 26.2
- Fabric Loader: 0.19.3+
- Fabric API: `0.161.2+26.2`
- Java: 25
- Fabric Loom: 1.17-SNAPSHOT
- Gradle: 9.5.1

В игре должны быть установлены Fabric Loader и Fabric API соответствующих версий. Скачанный JAR мода положи в папку `mods`.

## Горячие клавиши по умолчанию

| Действие | Клавиша |
|---|---|
| Меню | `'` (русская `Э`) |
| Ore ESP / X-Ray | `X` |
| Lava Finder | `L` |
| Auto Refill | `R` |
| Durability Guard | `J` |
| Fullbright | `B` |
| Переключение защиты предмета в инвентаре | Левый Alt + ЛКМ |

Сочетания можно переназначить в меню мода. Если клавиша конфликтует с Minecraft или другим модом, назначь другую.

## Настройки лавы

В разделе Visuals настраиваются радиус поиска, дистанция предупреждения и количество маркеров. Радиус по умолчанию — 12 блоков, максимум — 32. Вместо рамки на каждом блоке лавы отображаются разреженные маркеры.

## Конфигурация

Настройки хранятся в `config/MC_unnAllinOneMode_hackk.json`.

> Важно: наличие исходников и успешный запуск GitHub Actions ещё не равны полноценному игровому тестированию. Проверяй мод в отдельном профиле/мире. Правила конкретного сервера могут запрещать ESP и автоматизацию.
