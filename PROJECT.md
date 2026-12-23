# Arena Core 0.23.0

Оригинальный аренный Minecraft-мод: PvE-волны, PvP-дуэли, герои, прокачка, магазин, награды.

## Среда
| Компонент | Версия |
|---|---|
| Minecraft | 26.2 |
| Java | 25 |
| Fabric Loader (сборка) | 0.20.1 |
| Fabric API (сборка) | 0.161.2+26.2 |
| Loom | 1.20-SNAPSHOT |
| Gradle Wrapper | 9.9.4 |
| Venomloom (`acid`, runtime) | >=1.3.3 |
| Battle Mechanics (`battlehud`, runtime) | >=1.5.0 |

Исходники одного мода. Два зависимых мода устанавливаются отдельно на клиент и сервер. Они не входят в этот ZIP. Версию менять согласованно в build.gradle и fabric.mod.json.

## Архитектура
- `Core` — серверный entrypoint, Session на сервер, команды, события, синхронизация. `Draft` хранит участников и фазы WAITING → COUNTDOWN → BAN → PICK → PREPARE → RUNNING.
- `Waves` ведёт состояние раундов, мобов, возврат в лобби. `Duel` ведёт пару, подготовку, завершение дуэли. `Islands` и сохранённые gzip-ресурсы обеспечивают карту.
- `Core.Session.ninja` сопоставляет игрока состоянию героев (Sasuke и его наследники). Герои реализуют equip, cast, tick, clear, cd, visual. Проверки целей и боевой фазы есть в Sasuke.enemy/combat.
- `Shop`, `Books`, `Traders`, `MatchGold`, `Prizes`, `Stash` ведут предметы, кошелёк, бонусы, награды и тайник. `ShopRules` и другие *Rules хранят расчёты.
- `Panel` передаёт данные клиенту, `ArenaUI` рисует HUD и драфт, Market, RewardScreen, TribuneView, StashView — отдельные интерфейсы. При правке формата пакета обновлять обе стороны.
- `mixins` подключают существующие механики Minecraft. Перечень зарегистрированных mixin — arenacore.mixins.json.
- Правила и тесты находятся в том же пакете arena.core. См. FILE_MAP.md.

## Как собрать и получить JAR
Установить JDK 25. Из корня проекта:
```sh
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain assemble testClasses
```
JAR в build/libs/. В GitHub Actions см. workflow **Arena Core build** → Artifacts. Первое скачивание Gradle и зависимостей требует сети. Сборка не означает успешный запуск Minecraft.

## Состояние проверки
Исходный архив 0.23.0 ранее компилировался вручную с Java 25 и зависимостями, тогда прошли 12 main-тестов. Полный запуск в Minecraft не подтверждён. Новый инфраструктурный архив сохраняет исходный код и ресурсы без изменения. Workflow ещё не запускался на GitHub.

При подготовке инфраструктурного ZIP все 12 тестов расчётов дополнительно прошли на доступной Java 21 (только независимые от Minecraft классы); полный мод по-прежнему требует Java 25.
