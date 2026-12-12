# Где находить силовую броню в Minecraft 1.21.1

Выберите нужные строки и перенесите их в список `rules` раздела `[discovery]` в `config/powerarmor-common.toml`. В этом справочнике 5% на контейнер взяты для примера. Чтобы изменить частоту, замените `0.05` дробью от `0.0` до `1.0`. Допустимые серии — raider, t45, t51b, t60 и x01. Для выбора одной комнаты достаточно одной строки. Значения по умолчанию находятся в [образце конфигурации](powerarmor-common.toml).

- `frame` — каркас в добыче.
- `parked` — открытый костюм рядом с сундуком при наличии места.
- `mixed` — случайный вариант с выдачей каркаса при нехватке места.

В последнем поле можно ограничить правило конкретной структурой. Например, к строке для корабля добавьте `| minecraft:shipwreck_beached`, чтобы оставить только выброшенные на берег корабли. У данжа со спавнером это поле следует пропустить. При выборе вагонеток учитывайте, что положение для фильтра определяется в момент генерации содержимого.

Таблицы и ID структур сверены с ресурсами 1.21.1. Для модовых данжей и изменённых датапаками сооружений проверяйте фактический ID таблицы командой `/data get block X Y Z LootTable` до открытия контейнера.

## Примеры для копирования

```toml
[discovery]
enabled = true
rules = [
    "minecraft:chests/simple_dungeon | t45 | 0.05 | mixed",  # Подземелье со спавнером
    "minecraft:chests/abandoned_mineshaft | t45 | 0.05 | frame",  # Шахта, вагонетка
    "minecraft:chests/pillager_outpost | raider | 0.05 | parked | minecraft:pillager_outpost",  # Застава разбойников
    "minecraft:chests/desert_pyramid | t45 | 0.05 | frame | minecraft:desert_pyramid",  # Пирамида в пустыне
    "minecraft:chests/jungle_temple | t45 | 0.05 | mixed | minecraft:jungle_pyramid",  # Храм в джунглях
    "minecraft:chests/igloo_chest | t45 | 0.05 | frame | minecraft:igloo",  # Иглу
    "minecraft:chests/woodland_mansion | t51b | 0.05 | mixed | minecraft:mansion",  # Лесной особняк
    "minecraft:chests/buried_treasure | t45 | 0.05 | frame | minecraft:buried_treasure",  # Зарытый клад
    "minecraft:chests/shipwreck_treasure | t45 | 0.05 | frame",  # Корабль, сокровища
    "minecraft:chests/shipwreck_supply | t45 | 0.05 | frame",  # Корабль, припасы
    "minecraft:chests/shipwreck_map | t45 | 0.05 | frame",  # Корабль, карты
    "minecraft:chests/underwater_ruin_big | t45 | 0.05 | frame",  # Подводные руины, большие
    "minecraft:chests/underwater_ruin_small | t45 | 0.05 | frame",  # Подводные руины, малые
    "minecraft:chests/ruined_portal | t45 | 0.05 | mixed",  # Разрушенный портал
    "minecraft:chests/stronghold_corridor | t45 | 0.05 | mixed | minecraft:stronghold",  # Крепость, коридоры
    "minecraft:chests/stronghold_crossing | t45 | 0.05 | parked | minecraft:stronghold",  # Крепость, перекрёстки
    "minecraft:chests/stronghold_library | t60 | 0.05 | frame | minecraft:stronghold",  # Крепость, библиотека
    "minecraft:chests/ancient_city | t60 | 0.05 | mixed | minecraft:ancient_city",  # Древний город
    "minecraft:chests/ancient_city_ice_box | t60 | 0.05 | frame | minecraft:ancient_city",  # Древний город, ледник
    "minecraft:chests/nether_bridge | t60 | 0.05 | mixed | minecraft:fortress",  # Крепость Нижнего мира
    "minecraft:chests/bastion_treasure | t60 | 0.05 | mixed | minecraft:bastion_remnant",  # Бастион, сокровищница
    "minecraft:chests/bastion_bridge | t60 | 0.05 | parked | minecraft:bastion_remnant",  # Бастион, мост
    "minecraft:chests/bastion_hoglin_stable | t45 | 0.05 | mixed | minecraft:bastion_remnant",  # Бастион, стойла хоглинов
    "minecraft:chests/bastion_other | t45 | 0.05 | frame | minecraft:bastion_remnant",  # Бастион, прочие сундуки
    "minecraft:chests/end_city_treasure | x01 | 0.05 | mixed | minecraft:end_city",  # Город Края
    "minecraft:chests/trial_chambers/entrance | t45 | 0.05 | parked | minecraft:trial_chambers",  # Камеры испытаний, вход
    "minecraft:chests/trial_chambers/corridor | t45 | 0.05 | mixed | minecraft:trial_chambers",  # Камеры испытаний, коридор
    "minecraft:chests/trial_chambers/intersection | t45 | 0.05 | mixed | minecraft:trial_chambers",  # Камеры испытаний, перекрёсток
    "minecraft:chests/trial_chambers/intersection_barrel | t45 | 0.05 | frame | minecraft:trial_chambers",  # Камеры испытаний, бочка
    "minecraft:chests/trial_chambers/supply | t45 | 0.05 | frame | minecraft:trial_chambers",  # Камеры испытаний, припасы
    "minecraft:chests/village/village_armorer | t45 | 0.05 | mixed",  # Деревня, бронник
    "minecraft:chests/village/village_weaponsmith | t45 | 0.05 | frame",  # Деревня, оружейник
    "minecraft:chests/village/village_toolsmith | t45 | 0.05 | frame",  # Деревня, инструментальщик
]
```
