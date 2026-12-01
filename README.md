# ChunkAhead

Fabric-мод для Minecraft 1.21.1. Предзагружает чанки по ходу движения игрока
(чуть дальше дальности прорисовки), чтобы при беге и полёте на элитрах
не было фризов от подгрузки мира.

## Как собрать

1. Установи JDK 21.
2. Самый простой путь: скачай шаблон на https://fabricmc.net/develop/template,
   возьми из него папку `gradle/` и файлы `gradlew`, `gradlew.bat`
   и положи в эту папку (или просто установи Gradle 8.x).
3. В папке проекта выполни:

       ./gradlew build        (Windows: gradlew.bat build)

4. Готовый мод будет в `build/libs/chunkahead-1.0.0.jar`.
5. Положи .jar в папку `mods` вместе с Fabric API.

## Если не собирается

- Проверь версии в `gradle.properties` на https://fabricmc.net/develop
- Код написан под Yarn mappings 1.21.1. В других версиях Minecraft
  (особенно 1.21.2+) нужно править работу с `ChunkTicketType`.

## Настройки

Все параметры лежат константами в начале `ChunkAheadMod.java`:
дальность предзагрузки, минимальная скорость, время жизни тикета.
