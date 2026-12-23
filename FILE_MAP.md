# Карта исходников Arena Core 0.23.0

Префикс J = `src/main/java/arena/core/`, R = `src/main/resources/`, T = `src/test/java/arena/core/`.
Все имена .java в таблице относятся к J или его подпапке mixin. Открывай первую колонку файлов, затем дополнительные только при необходимости.

| Что поменять | Начать с | Связанные файлы / точки входа |
|---|---|---|
| ХП героя, класс, список, бан, выбор | Draft.java | Core.java: Session.equip, фазы; ArenaUI.java: Cards |
| Реген, лечение | HeroRules.java | Core.java: Session.regen, Session.tick; ShopRules.extraRegen; Shop.healing; Wards, Relics; mixin/WaveLoot |
| Марионетка, Шут, Тёмный дух | Trio.java | TrioInfo (названия, КД, лор), TrioRules (страх, взрыв), Core (события), Waves (цели мобов), Chaos, mixin/CopySkin, ActionClick |
| Саске | Sasuke.java | HeroRules.cooldown, ArenaUI.Cards |
| Пейн | Pain.java | ArenaEffects, Core |
| Воин, Лучник, Мясник | Fighters.java | names, desc, cdSec, index; Core, mixin/WaveLoot |
| Артас, Берсерк | Winter.java | names, info, cool; HeroRules.fury; Traders.damage |
| Итачи, Король пауков | Duo.java | name, info, cool; Spirit (клиентские эффекты), Targeting |
| Общий навык остальных героев | Skills.java | Draft.Hero.skill, Core, ArenaUI |
| Активация умений, бинды, КД | Core.java: команда /csc slot | Sasuke.binding, cd; Relics.cd; ArenaUI |
| Волны, спавн и боссы | Waves.java, RoundPlan.java | Spawns, Balance, Core.child, mixin/Summons |
| Овертайм | Overtime.java | Waves, Balance |
| Дуэли и подготовка | Duel.java, DuelPlan.java | Waves, Balance.lethal |
| Ставки виртуального золота | DuelBets.java, Tribune.java | Duel, TribuneView, DuelInventory, MatchGold; Core: /csc bet |
| Тестовые серверные боты | Bots.java, BotPlayer.java, BotRules.java | Core: /csc bots, Draft, Waves, Shop, Prizes, Tribune |
| Арены, точки телепорта, команды | Islands.java, Core.java | Point, Waves, Duel; R/islands/*.gz |
| Экономика, книги, прокачка | HeroRules.java, MatchGold.java, Books.java | Traders, Core.Session.bonus, Shop |
| Предметы, цены, рецепты | ShopRules.java, Shop.java | Market, Relics, Wards |
| Магический/физический урон, щиты | Shop.java: modify | ArenaEffects.pure, Sasuke.magic, Fighters.outgoing, Core.scaleHit, Wards; mixin/WaveLoot |
| Награды и дроп | PrizePlan.java, Prizes.java, Books.java | RewardScreen, mixin/WaveLoot |
| Стэш | Stash.java, StashRules.java | StashView, Core, mixin/SlotOrigin, InventoryProtection |
| HUD, здоровье, список игроков | ArenaUI.java | Panel, Core.Session.sync, mixin/PlayerHealth |
| Цвета названий урона и описания | TrioInfo.java, TrioRules.java | Core.c, Market, ArenaUI.Cards; Shop |
| Смена предметов, голод, смерть и восстановление | Gear.java, Core.java | mixin/ArenaFood, DropProtection, InventoryProtection, WaveLoot |
| Отображение/скрытие копий, страх | Trio.java | Chaos, mixin/CopySkin, ActionClick, PlayerHealth, Targeting |
| Предотвращение разрушения, огонь, солнце | mixin/Combat.java, FireExpiry.java, Sunlight.java | Gear, Waves |
| Звуки и модели | R/assets/arenacore/ | sounds.json, sounds/, items/, models/, textures/, lang/ |
| Зависимости и версия | build.gradle | settings.gradle, gradle/wrapper/gradle-wrapper.properties, R/fabric.mod.json, R/arenacore.mixins.json |

## Тесты по областям
| Область | T/<файл> |
|---|---|
| Герои, базовые формулы | HeroTest.java, TrioTest.java |
| Драфт и боты | DraftTest.java, BotRulesTest.java |
| Волны, баланс, овертайм | RoundTest.java, BalanceTest.java, OvertimeTest.java |
| Дуэли, ставки | DuelTest.java, DuelBetsTest.java |
| Экономика, магазин, награды | MatchGoldTest.java, ShopTest.java, PrizeTest.java |
| Стэш | StashTest.java |

Тесты — обычные Java main-классы. Не предполагается, что Gradle test автоматически найдёт их.
