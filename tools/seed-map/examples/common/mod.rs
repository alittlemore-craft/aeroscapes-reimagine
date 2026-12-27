use seed_map::{sites::SETS, terrain::starts};
use std::{env, io};

pub fn selection() -> io::Result<Vec<bool>> {
    let selected: Vec<_> = SETS.iter().map(|set| starts::uses_jigsaw(set.id)).collect();
    if !selected.contains(&true) {
        return Err(io::Error::other("Empty Jigsaw profile"));
    }
    if let Ok(value) = env::var("SET") {
        let mut filter = vec![false; SETS.len()];
        for id in value.split(',').map(str::trim) {
            let index = SETS
                .iter()
                .position(|set| set.id == id)
                .filter(|&i| selected[i])
                .ok_or_else(|| io::Error::other(format!("Unknown Jigsaw set filter {id}")))?;
            filter[index] = true;
        }
        return Ok(filter);
    }
    Ok(selected)
}
