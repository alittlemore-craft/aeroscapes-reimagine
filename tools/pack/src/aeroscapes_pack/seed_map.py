"""Build the offline seed map's 1.6.0 profiles from initialized server registries."""

import gzip
import math
import re
import struct
from pathlib import Path

from aeroscapes_pack.data import PackError, Table, array, field, integer, json_value, table

type Leaf = tuple[str, tuple[int, ...]]
type Registry = dict[str, list[str]]

# Keep the existing filter order and group the remaining sets by namespace.
NAMES = {
    "aeroscapes_reimagine:island_stops": "Островные стоянки",
    "aeroscapes_reimagine:landing_decks": "Посадочные площадки",
    "aeroscapes_reimagine:island_dwelling": "Одинокий дом",
    "aeroscapes_reimagine:surface_landmarks": "Мельницы и обсерватории",
    "aeroscapes_reimagine:surface_discoveries": "Малые постройки",
    "skyvillages:skyvillage": "Небесная деревня",
    "minecraft:trial_chambers": "Камеры испытаний",
    "minecraft:buried_treasures": "Зарытое сокровище",
    "philipsruins:ancient_dungeon": "Древнее подземелье",
    "philipsruins:lost_soul_city": "Город заблудших душ",
    "terralith:underground": "Подземелья Terralith",
    "nova_structures:deepslate_camp": "Глубинный лагерь",
    "aeroscapes_reimagine:airborne_expeditions": "Воздушные экспедиции",
    "aeroscapes_reimagine:rescue_camps": "Спасательные лагеря",
    "aeroscapes_reimagine:surface_desert_houses": "Пустынные дома",
    "aeroscapes_reimagine:tethered_airships": "Пришвартованные дирижабли",
    "minecraft:ancient_cities": "Древние города",
    "minecraft:desert_pyramids": "Пустынные пирамиды",
    "minecraft:igloos": "Иглу",
    "minecraft:jungle_temples": "Храмы в джунглях",
    "minecraft:mineshafts": "Заброшенные шахты",
    "minecraft:ocean_monuments": "Подводные крепости",
    "minecraft:ocean_ruins": "Подводные руины",
    "minecraft:pillager_outposts": "Аванпосты разбойников",
    "minecraft:ruined_portals": "Разрушенные порталы",
    "minecraft:shipwrecks": "Затонувшие корабли",
    "minecraft:strongholds": "Крепости Края",
    "minecraft:swamp_huts": "Хижины ведьм",
    "minecraft:trail_ruins": "Руины троп",
    "minecraft:villages": "Деревни",
    "minecraft:woodland_mansions": "Лесные особняки",
    "betterarcheology:archeology_sites": "Места раскопок",
    "betterarcheology:fossil_sites": "Ископаемые останки",
    "betterarcheology:underwater_ruins": "Подводные раскопки",
    "betterend:eternal_portal": "Вечный портал",
    "cr_aero_structures:boat_set": "Лодки",
    "cr_aero_structures:cr_aero_structures": "Дирижабли и аэростаты",
    "explorify:badlands_pyramids": "Пирамиды пустошей",
    "explorify:campsites": "Походные лагеря",
    "explorify:dark_forest_settlements": "Поселения тёмного леса",
    "explorify:desert_shrines": "Пустынные святилища",
    "explorify:farmsteads": "Фермы",
    "explorify:guide_posts": "Указатели Explorify",
    "explorify:mangrove_huts": "Мангровые хижины",
    "explorify:mausoleums": "Мавзолеи",
    "explorify:ruins": "Руины Explorify",
    "explorify:supply_caches": "Тайники с припасами",
    "explorify:taverns": "Таверны Explorify",
    "explorify:watchtowers": "Сторожевые башни",
    "galosphere:forgotten_ruins": "Забытые руины",
    "galosphere:pink_salt_shrine": "Святилище розовой соли",
    "hybrid_aquatic:whale_falls": "Останки китов",
    "irons_spellbooks:catacombs": "Катакомбы",
    "irons_spellbooks:evoker_fort": "Форт заклинателя",
    "irons_spellbooks:ice_spider_den": "Логово ледяных пауков",
    "irons_spellbooks:impaled_icebreaker": "Разбитый ледокол",
    "irons_spellbooks:mangrove_hut": "Хижина мага в манграх",
    "irons_spellbooks:mountain_tower": "Горная башня",
    "irons_spellbooks:pyromancer_tower": "Башня пироманта",
    "minecolonies:amazon_camp": "Лагерь амазонок",
    "minecolonies:barbarian_camp": "Лагерь варваров",
    "minecolonies:desert_camp": "Пустынный лагерь",
    "minecolonies:empty_colony": "Покинутая колония",
    "minecolonies:ship": "Корабль MineColonies",
    "nova_structures:badlands_miner_outpost": "Застава шахтёров",
    "nova_structures:badlands_miner_outpost_mineshafts": "Шахты при заставе",
    "nova_structures:bunker": "Бункер",
    "nova_structures:conduit_ruin": "Руины с морским источником",
    "nova_structures:creeping_crypt": "Заросший склеп",
    "nova_structures:desert_ruins": "Пустынные руины",
    "nova_structures:firewatch_towers": "Пожарные вышки",
    "nova_structures:illager_camp": "Лагерь злодеев",
    "nova_structures:illager_hideout": "Укрытие злодеев",
    "nova_structures:jungle_ruins": "Руины в джунглях",
    "nova_structures:mangrove_witch_hut": "Хижина ведьмы в манграх",
    "nova_structures:remnants": "Остатки построек",
    "nova_structures:ruin_town": "Разрушенный город",
    "nova_structures:shrine_tower": "Башня святилища",
    "nova_structures:shrines": "Боевые святилища",
    "nova_structures:stray_fort": "Крепость зимогоров",
    "nova_structures:swamp_structure": "Болотные постройки",
    "nova_structures:taverns": "Таверны Nova",
    "nova_structures:trident_trial_monument": "Испытание трезубца",
    "nova_structures:undead_crypt": "Склеп нежити",
    "nova_structures:underground_house": "Подземный дом",
    "nova_structures:villages_birch": "Берёзовые деревни",
    "nova_structures:villages_jungle": "Деревни в джунглях",
    "nova_structures:villages_swamp": "Болотные деревни",
    "nova_structures:wells": "Колодцы",
    "nova_structures:wild_ruin": "Дикие руины",
    "philipsruins:ancient_crypt": "Древний склеп",
    "philipsruins:ancient_ruins": "Древние руины",
    "philipsruins:ancient_towers": "Древние башни",
    "philipsruins:field_stone_ruins": "Руины среди полей",
    "philipsruins:field_stone_ruins_rocks": "Камни в полях",
    "philipsruins:level_one_ruins": "Руины первого уровня",
    "philipsruins:level_three_ruins": "Руины третьего уровня",
    "philipsruins:level_two_ruins": "Руины второго уровня",
    "philipsruins:ocean_fortress_main": "Океанская крепость",
    "philipsruins:ocean_ruins": "Океанские руины",
    "philipsruins:pumpkin_ruins": "Тыквенные руины",
    "philipsruins:rare_ruin": "Редкие руины",
    "philipsruins:underground_structures": "Подземные руины",
    "ribbits:ribbit_village": "Деревня риббитов",
    "sky_fauna:giant_sky_ray_fossil": "Скелет небесного ската",
    "sky_fauna:giant_whale_fossil": "Скелет гигантского кита",
    "sky_fauna:long_necked_flyer_fossil": "Скелет длинношеего летуна",
    "spawn:ant_mount": "Муравейник",
    "spawn:cold_island": "Холодный остров",
    "spawn:dodo_island": "Остров додо",
    "spawn:octopolis": "Октополис",
    "spawn:sandy_island": "Песчаный остров",
    "spawn:tide_pool": "Приливный бассейн",
    "spawn:tropical_island": "Тропический остров",
    "spawn:volcanic_island": "Вулканический остров",
    "supplementaries:galleons": "Галеоны",
    "supplementaries:road_signs": "Дорожные указатели",
    "terralith:mage": "Башни магов",
    "terralith:rare_dungeon": "Шпиль Terralith",
    "terralith:rare_village": "Укреплённые деревни",
    "terralith:regular": "Постройки Terralith",
    "terralith:rubble": "Обломки Terralith",
    "terralith:underground_dungeon": "Ледяное подземелье",
    "wetland_whimsy:wetland_ruins": "Руины на болотах",
    "wetland_whimsy:witch_hut": "Болотная хижина ведьмы",
}

GRID_TYPES = {
    "minecraft:random_spread",
    "yungsapi:enhanced_random_spread",
}
REDUCERS = {
    "default": "Default",
    "legacy_type_1": "Legacy1",
    "legacy_type_2": "Legacy2",
    "legacy_type_3": "Legacy3",
}


def _key(value: object) -> str:
    if not isinstance(value, str) or not re.fullmatch(r"[a-z0-9._-]+:[a-z0-9._/-]+", value):
        raise PackError(f"Invalid registry key {value!r}")
    return value


def _rows(path: Path, header: str) -> Registry:
    lines = iter(path.read_text(encoding="utf-8").splitlines())
    columns = header.split()
    if next(lines, "").split("\t") != columns:
        raise PackError(f"{path}: expected columns {header}")
    records: Registry = {}
    for number, line in enumerate(lines, 2):
        key, *values = line.split("\t")
        if key in records or len(values) + 1 != len(columns):
            raise PackError(f"{path}:{number}: duplicate key or missing fields for {key}")
        records[_key(key)] = values
    return records


def _climate(root: Path) -> bytes:
    trees: list[list[int | Leaf]] = []
    labels: set[str] = set()
    values: set[int] = set()
    for prefix, regions in (("", range(6)), ("slices-", range(1, 2))):
        rows = iter((root / f"{prefix}trees.tsv").read_text(encoding="utf-8").splitlines())
        lines = (root / f"{prefix}topology.txt").read_text(encoding="utf-8").splitlines()
        columns = "region biome t0 t1 h0 h1 c0 c1 e0 e1 d0 d1 w0 w1 offset"
        if next(rows, "").split("\t") != columns.split() or len(lines) != len(regions):
            raise PackError(f"Missing {prefix}trees header or wrong number of regions")
        for region, line in zip(regions, lines, strict=True):
            tree: list[int | Leaf] = []
            pending = 1
            for token in line.split():
                if token not in {"0", "1", "2", "3", "4", "5", "6"} or not pending:
                    raise PackError(f"Invalid climate topology in region {region}")
                count = int(token)
                pending += count - 1
                if count:
                    tree.append(count)
                    continue
                row = next(rows, "").split("\t")
                if len(row) != 15 or row[0] != str(region):
                    raise PackError(f"Missing or malformed climate row in region {region}")
                biome = _key(row[1])
                try:
                    bounds = tuple(map(int, row[2:]))
                except ValueError as error:
                    raise PackError(f"Invalid climate values for {biome}") from error
                if (
                    min(bounds) < -32768
                    or max(bounds) > 32767
                    or any(bounds[i] > bounds[i + 1] for i in range(0, 12, 2))
                ):
                    raise PackError(f"Invalid climate intervals for {biome}")
                labels.add(biome)
                values.update(bounds)
                tree.append((biome, bounds))
            if pending:
                raise PackError(f"Incomplete climate topology in region {region}")
            trees.append(tree)
        if next(rows, None) is not None:
            raise PackError(f"Extra climate rows in {prefix}trees.tsv")
    if len(labels) > 249 or len(values) > 255:
        raise PackError("Climate profile exceeds the one-byte palette format")
    ids = {name: i for i, name in enumerate(sorted(labels))}
    palette = {v: i for i, v in enumerate(sorted(values))}
    # Inner nodes store the child count. Leaf IDs start at seven.
    out = bytearray("\n".join(ids).encode() + b"\0")
    out.extend(struct.pack(f"<B{len(palette)}h", len(palette), *palette))
    for tree in trees:
        for node in tree:
            if isinstance(node, int):
                out.append(node)
            else:
                name, bounds = node
                out.append(ids[name] + 7)
                out.extend(palette[v] for v in bounds)
    return bytes(out)


def _mineshafts(structures: Registry) -> str:
    lines = []
    for key in ("minecraft:mineshaft_mesa", "minecraft:mineshaft"):
        if key not in structures:
            raise PackError(f"Missing {key} in structure registry")
        names = sorted(_key(name) for name in structures[key][2].split(","))
        lines.append(f"{key}\t{','.join(names)}")
    return "\n".join(lines) + "\n"


def _stops(root: Path, structures: Registry) -> str:
    def allowed(kind: str, count: int) -> set[str]:
        members = [
            row[2] for row in structures.values() if row[0] == f"aeroscapes_reimagine:{kind}"
        ]
        if len(members) != count or len(set(members)) != 1:
            raise PackError(f"Expected {count} {kind} structures with a shared biome list")
        return {_key(item) for item in members[0].split(",")}

    overworld = allowed("island_stop", 15)
    if allowed("airborne_expedition", 11) != overworld | {"aeroscapes_reimagine:void"}:
        raise PackError("Airship biomes must include the Overworld and the void")
    biomes = _rows(
        root / "biomes.tsv",
        "biome temperature precipitation cave underground beach ocean forest taiga",
    )
    if unknown := overworld - biomes.keys():
        raise PackError(f"Unknown island stop biomes {sorted(unknown)}")
    lines = ["biome\ttemperature\tflags"]
    for name, row in sorted(biomes.items()):
        temperature, *flags = row
        try:
            value = float(temperature)
            struct.pack("<f", value)
        except (ValueError, OverflowError) as error:
            raise PackError(f"Invalid temperature for {name}") from error
        if (
            not math.isfinite(value)
            or "_" in temperature
            or temperature.strip() != temperature
            or set(flags) - {"true", "false"}
        ):
            raise PackError(f"Invalid biome data for {name}")
        rain, cave, underground, beach, ocean, forest, taiga = (flag == "true" for flag in flags)
        if name in overworld or rain:
            bits = (name in overworld, rain, cave or underground, ocean, beach, forest or taiga)
            mask = "".join(key for key, enabled in zip("wpuobf", bits, strict=True) if enabled)
            lines.append(f"{name}\t{temperature}\t{mask}")
    return "\n".join(lines) + "\n"


def _tag(tags: Registry, name: str) -> list[str]:
    if name not in tags or not tags[name][0]:
        raise PackError(f"Missing or empty tag {name}")
    return sorted(_key(item) for item in tags[name][0].split(","))


def _symbol(key: str) -> str:
    return "RULE_" + re.sub("[^a-z0-9]", "_", key).upper()


def _number(record: Table, name: str, key: str) -> int:
    value = integer(record.get(name), f"{key}.{name}")
    if value >= 2**31:
        raise PackError(f"{key}.{name} exceeds Java integer range")
    return value


def _sites(root: Path, structures: Registry) -> str:
    active = _rows(root / "sets.tsv", "set json")
    registry = _rows(root / "sets_all.tsv", "set json")
    tags = _rows(root / "set_tags.tsv", "tag members")
    biome_tags = _rows(root / "biome_tags.tsv", "tag members")
    if active.keys() != NAMES.keys():
        raise PackError(f"Unexpected Overworld sets {sorted(active.keys() ^ NAMES.keys())}")
    placements: dict[str, str] = {}
    visiting: set[str] = set()

    def record(key: str) -> Table:
        if key not in registry:
            raise PackError(f"Unknown structure set {key}")
        return table(json_value(registry[key][0], key), key)

    def resolve(key: str) -> str:
        if key in placements:
            return placements[key]
        if key in visiting:
            raise PackError(f"Cyclic exclusion at {key}")
        visiting.add(key)
        rule = table(record(key).get("placement"), key)
        kind = field(rule, "type", key)
        if kind in GRID_TYPES:
            result = f"Placement::Grid({grid(key, rule)})"
        elif key == "minecraft:strongholds" and kind == "minecraft:concentric_rings":
            result = "Placement::Strongholds"
        elif key == kind == "spawn:dodo_island":
            if _number(rule, "salt", key) != 123456789:
                raise PackError("Unexpected salt for spawn:dodo_island")
            result = "Placement::Dodo"
        else:
            raise PackError(f"{key}: unexpected placement {kind}")
        visiting.remove(key)
        placements[key] = result
        return result

    def grid(key: str, rule: Table) -> str:
        step, gap, salt = (
            _number(rule, field_name, key) for field_name in ("spacing", "separation", "salt")
        )
        if not gap < step <= 4096:
            raise PackError(f"Invalid spacing or separation in {key}")
        base = f"grid({step}, {gap}, {salt})"
        fields: list[str] = []
        spread = rule.get("spread_type", "linear")
        if spread == "triangular":
            fields.append("triangular: true")
        elif spread != "linear":
            raise PackError(f"Invalid spread for {key}")
        frequency = rule.get("frequency", 1)
        reducer = rule.get("frequency_reduction_method", "default")
        if not isinstance(reducer, str) or reducer not in REDUCERS:
            raise PackError(f"Invalid frequency reducer for {key}")
        if (
            isinstance(frequency, bool)
            or not isinstance(frequency, (int, float))
            or not 0 <= frequency <= 1
        ):
            raise PackError(f"Invalid frequency for {key}")
        if frequency != 1:
            fields.append(f"frequency: {float(frequency)}")
            fields.append("method: Frequency::" + REDUCERS[reducer])
        exclusions: list[tuple[str, int]] = []
        # Supplementaries 3.6.8 serializes its custom placement as vanilla.
        # Restore the two exclusions omitted by the codec from galleons.json.
        if key == "supplementaries:galleons":
            exclusions.extend([("minecraft:villages", 16), ("minecraft:ocean_monuments", 5)])
        for name in ("exclusion_zone", "enhanced_exclusion_zone"):
            if name not in rule:
                continue
            zone = table(rule[name], f"{key}.{name}")
            radius = _number(zone, "chunk_count", key)
            others = zone.get("other_set")
            if isinstance(others, str):
                targets = _tag(tags, others[1:]) if others.startswith("#") else [_key(others)]
            else:
                targets = sorted(_key(item) for item in array(others, key))
            if not targets or not 1 <= radius <= 16:
                raise PackError(f"Invalid exclusion for {key}")
            exclusions.extend((target, radius) for target in targets)
        if exclusions:
            pairs = []
            for other, radius in exclusions:
                if resolve(other) == "Placement::Dodo":
                    raise PackError(f"Cannot use {other} as an exclusion")
                pairs.append(f"({_symbol(other)}, {radius})")
            fields.append("exclusions: &[" + ", ".join(pairs) + "]")
        return "Grid { " + ", ".join(fields) + ", .." + base + " }" if fields else base

    sets: list[str] = []
    for key, name in NAMES.items():
        data = record(key)
        if data != json_value(active[key][0], key):
            raise PackError(f"Mismatched registry data for {key}")
        resolve(key)
        sets.append(
            f'    Set {{ id: "{key}", name: "{name}", placement: {_symbol(key)}, members: &['
        )
        total = 0
        for entry in array(data.get("structures"), key):
            member = table(entry, key)
            structure = _key(member.get("structure"))
            if structure not in structures:
                raise PackError(f"{key}: unknown member {structure}")
            weight = _number(member, "weight", key)
            total += weight
            if not weight or total >= 2**31:
                raise PackError(f"Invalid weights for {key}")
            sets.append(f'        Member {{ id: "{structure}", weight: {weight} }},')
        if not total:
            raise PackError(f"Empty structure set {key}")
        sets.append("    ] },")
    stronghold = "minecraft:strongholds"
    rings = table(record(stronghold).get("placement"), stronghold)
    args = tuple(_number(rings, name, stronghold) for name in ("distance", "spread", "count"))
    if min(args) == 0:
        raise PackError("Invalid stronghold ring parameters")
    preferred = field(rings, "preferred_biomes", stronghold).removeprefix("#")
    lines = ["// Generated by aeroscapes-pack seed-map from the 1.6.0 Overworld registry."]
    lines.append(f"pub(crate) const STRONGHOLD_RINGS: (i32, i32, i32) = {args};")
    lines.append("pub(crate) const STRONGHOLD_BIOMES: &[&str] = &[")
    lines.extend(f'    "{name}",' for name in _tag(biome_tags, preferred))
    lines.append("];")
    for key, rule in sorted(placements.items()):
        lines.append(f"const {_symbol(key)}: Placement = {rule};")
    lines.append("pub(crate) const DODO_BIOMES: &[&str] = &[")
    lines.extend(f'    "{name}",' for name in _tag(biome_tags, "spawn:dodo_island_generates"))
    lines.append("];")
    return "\n".join([*lines, "", "pub const SETS: &[Set] = &[", *sets, "];", ""])


def _jigsaw(root: Path, structures: Registry) -> bytes:
    """Attach the rule chain and resolved biome IDs to the live template pools."""
    selected: set[str] = set()
    templates: set[str] = set()
    masks: set[str] = set()
    required: set[str] = set()
    graph = (root / "jigsaw.tsv").read_text(encoding="utf-8")
    widths = {"set": 2, "pool": 3, "entry": 8, "template": 5, "mask": 3, "joint": 12}
    for number, line in enumerate(graph.splitlines(), 1):
        fields = line.split("\t")
        if widths.get(fields[0]) != len(fields):
            raise PackError(f"Invalid Jigsaw record at line {number}")
        key = _key(fields[1])
        if fields[0] == "set":
            if key in selected:
                raise PackError(f"Duplicate Jigsaw set {key}")
            selected.add(key)
        elif fields[0] == "entry":
            required.add(_key(fields[3]))
            if fields[4] not in {"feature", "empty", "single", "list"} or fields[5] not in {
                "rigid",
                "terrain_matching",
            }:
                raise PackError(f"Unknown pool entry in {key}")
        elif fields[0] == "template":
            templates.add(key)
        elif fields[0] == "mask":
            masks.add(key)
    if masks != templates or required != templates:
        raise PackError("Jigsaw templates and masks do not match the pool entries")
    sets = _rows(root / "sets.tsv", "set json")
    if len(selected) != 82 or not selected <= sets.keys():
        raise PackError("Expected 82 active Jigsaw sets for the 1.6.0 profile")
    rules: set[str] = set()
    for key in selected:
        value = table(json_value(sets[key][0], key), key)
        for member in array(value.get("structures"), key):
            record = table(member, key)
            rules.add(_key(field(record, "structure", key)))
    parts = [graph]
    for name in sorted(rules):
        if name not in structures:
            raise PackError(f"Missing Jigsaw structure {name}")
        _, _, biomes, raw = structures[name]
        rule = table(json_value(raw, name), name)
        while "delegate" in rule:
            rule = table(rule["delegate"], name)
        if field(rule, "type", name) != "minecraft:jigsaw":
            raise PackError(f"Unexpected non-Jigsaw delegate in {name}")
        parts.append(f"rule\t{name}\t{biomes}\t{raw}\n")
    if len(rules) != 179:
        raise PackError("Expected 179 Jigsaw structures for the 1.6.0 profile")
    return gzip.compress("".join(parts).encode(), mtime=0)


def generate(input_dir: Path, out: Path, layer: str) -> None:
    """Regenerate one profile layer from a matching registry dump."""
    if layer == "biomes":
        files = {"data/overworld-1.6.0.bin": _climate(input_dir)}
    elif layer == "structures":
        structures = _rows(input_dir / "structures.tsv", "structure type tag biomes json")
        files = {
            "src/sites_profile.rs": _sites(input_dir, structures).encode(),
            "data/jigsaw-1.6.0.tsv.gz": _jigsaw(input_dir, structures),
            "data/discoveries-1.6.0.tsv": (input_dir / "discoveries.tsv").read_bytes(),
            "data/island-stops-1.6.0.tsv": _stops(input_dir, structures).encode(),
            "data/mineshafts-1.6.0.tsv": _mineshafts(structures).encode(),
        }
    else:
        raise PackError(f"Unknown seed-map layer {layer}")
    for name, content in files.items():
        target = out / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(content)
