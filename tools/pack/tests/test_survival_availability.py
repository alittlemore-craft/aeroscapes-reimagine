from pathlib import Path

from aeroscapes_pack.data import array, read_json, read_toml, table
from aeroscapes_pack.models import Project


def test_endurance_survival_labels_match_acquisition() -> None:
    pack = Project.discover(Path.cwd()).pack
    config = read_toml(pack / "config/endurance-common.toml")
    rules = pack / "global_packs/required_data/aeroscapes_reimagine_rules/data"
    tag = rules / "aeroscapes_reimagine/tags/item/unavailable_in_survival.json"
    labels = array(table(read_json(tag), str(tag))["values"], str(tag))
    permanent = {
        "endurance:heartroot",
        "endurance:emberheart",
        "endurance:vitality_elixir_1",
        "endurance:vitality_elixir_2",
    }
    temporary = {
        f"endurance:{kind}_{item}"
        for kind in ("energizing", "enduring")
        for item in ("mixture", "elixir_1", "elixir_2", "elixir_3")
    } | {"endurance:efficiency_elixir"}
    obtainable = (
        config["permanentProgressionEnabled"] and config["permanentProgressionAcquisitionEnabled"]
    )
    labelled = {item for item in permanent | temporary if item in labels}
    assert labelled == (set() if obtainable else permanent)
