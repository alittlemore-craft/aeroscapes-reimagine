//! Optional developer reference. The ordinary seed-only path never reads a survey.
use crate::sites::SETS;
use std::collections::BTreeSet;
use std::{
    fs,
    io::{self, Error},
    path::Path,
};

#[derive(Clone, Copy, Debug)]
pub struct Start {
    pub set: usize,
    pub chunk: [i32; 2],
    pub id: &'static str,
    pub pieces: usize,
    pub position: [i32; 3],
}

pub struct Survey {
    pub seed: i64,
    pub radius: i32,
    pub points: Vec<Start>,
    pub grids: BTreeSet<(i32, i32, usize)>,
}

fn invalid() -> Error {
    Error::new(
        io::ErrorKind::InvalidData,
        "Неполный или несовместимый замер структур",
    )
}

fn number(meta: &str, key: &str) -> io::Result<i64> {
    meta.split_whitespace()
        .find_map(|f| f.split_once('=').filter(|p| p.0 == key))
        .and_then(|p| p.1.parse::<i64>().ok())
        .ok_or_else(invalid)
}
impl Survey {
    pub fn read(path: &Path) -> io::Result<Self> {
        let meta = fs::read_to_string(path.join("survey-summary.txt"))?;
        let starts = fs::read_to_string(path.join("starts.tsv"))?;
        let grids = fs::read_to_string(path.join("candidates.tsv"))?;
        Self::parse(&meta, &starts, &grids)
    }
    fn parse(meta: &str, starts: &str, candidates: &str) -> io::Result<Self> {
        let radius = i32::try_from(number(meta, "radius")?).map_err(|_| invalid())?;
        if !(1..=256).contains(&radius)
            || number(meta, "sets")? != SETS.len() as i64
            || number(meta, "checks")? < 1
        {
            return Err(invalid());
        }
        let survey = Self::records(meta, starts, candidates, radius, |x, z| {
            (-radius..radius).contains(&x) && (-radius..radius).contains(&z)
        })?;
        if survey.grids.len() as i64 != number(meta, "candidates")? {
            return Err(invalid());
        }
        Ok(survey)
    }

    /// Score selected remote chunks separately. They are not a continuous
    /// area and cannot be used to infer regional coverage.
    pub fn targets(&self, path: &Path) -> io::Result<(Self, Vec<[i32; 2]>)> {
        let meta = fs::read_to_string(path.join("extra-summary.txt"))?;
        if number(&meta, "seed")? != self.seed {
            return Err(invalid());
        }
        let mut targets = BTreeSet::new();
        let checks = fs::read_to_string(path.join("extra_checks.tsv"))?;
        for row in checks.lines().skip(1) {
            let mut fields = row.split('\t');
            let mut value = || fields.next().ok_or_else(invalid);
            if value()?.parse::<i64>().ok() != Some(self.seed) {
                return Err(invalid());
            }
            let x = value()?.parse::<i32>().map_err(|_| invalid())?;
            let z = value()?.parse::<i32>().map_err(|_| invalid())?;
            if x.unsigned_abs() > 1875000
                || z.unsigned_abs() > 1875000
                || value()? != "true"
                || !targets.insert([x, z])
            {
                return Err(invalid());
            }
        }
        if targets.len() as i64 != number(&meta, "checks")? {
            return Err(invalid());
        }
        let extra = Self::records(
            &meta,
            &fs::read_to_string(path.join("extra_starts.tsv"))?,
            &fs::read_to_string(path.join("extra_candidates.tsv"))?,
            0,
            |x, z| targets.contains(&[x, z]),
        )?;
        Ok((extra, targets.into_iter().collect()))
    }
    fn records(
        meta: &str,
        starts: &str,
        candidates: &str,
        radius: i32,
        inside: impl Fn(i32, i32) -> bool,
    ) -> io::Result<Self> {
        let seed = number(meta, "seed")?;
        if number(meta, "mismatches")? != 0 {
            return Err(invalid());
        }
        let mut grids = BTreeSet::new();
        let mut rows = candidates.lines();
        if rows.next() != Some("seed\tx\tz\tset") {
            return Err(invalid());
        }
        for row in rows {
            let f: Vec<_> = row.split('\t').collect();
            if f.len() != 4 || f[0].parse::<i64>().ok() != Some(seed) {
                return Err(invalid());
            }
            let x = f[1].parse::<i32>().map_err(|_| invalid())?;
            let z = f[2].parse::<i32>().map_err(|_| invalid())?;
            let set = SETS.iter().position(|s| s.id == f[3]).ok_or_else(invalid)?;
            if !inside(x, z) || !grids.insert((x, z, set)) {
                return Err(invalid());
            }
        }
        let mut rows = starts.lines();
        if rows.next()
            != Some(
                "seed\tx\tz\tstructure\tpieces\tminX\tminY\tminZ\tmaxX\tmaxY\tmaxZ\tanchorX\tanchorY\tanchorZ\tfacing",
            )
        {
            return Err(invalid());
        }
        let mut points = Vec::new();
        let mut seen = std::collections::HashSet::new();
        for row in rows {
            let f: Vec<_> = row.split('\t').collect();
            if f.len() != 15 || f[0].parse::<i64>().ok() != Some(seed) {
                return Err(invalid());
            }
            let n = |i: usize| f[i].parse::<i32>().map_err(|_| invalid());
            let (cx, cz) = (n(1)?, n(2)?);
            let (x, y, z) = (n(11)?, n(12)?, n(13)?);
            if !inside(cx, cz)
                || n(4)? <= 0
                || x.abs_diff(cx * 16) > 512
                || z.abs_diff(cz * 16) > 512
                || !(-512..=1024).contains(&y)
                || !seen.insert((cx, cz, f[3]))
            {
                return Err(invalid());
            }
            let (set, id) = SETS
                .iter()
                .enumerate()
                .filter(|(i, _)| grids.contains(&(cx, cz, *i)))
                .find_map(|(i, s)| s.members.iter().find(|m| m.id == f[3]).map(|m| (i, m.id)))
                .ok_or_else(invalid)?;
            points.push(Start {
                set,
                chunk: [cx, cz],
                id,
                pieces: n(4)? as usize,
                position: [x, y, z],
            });
        }
        if points.len() as i64 != number(meta, "valid")? {
            return Err(invalid());
        }
        Ok(Self {
            seed,
            radius,
            points,
            grids,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn incomplete_or_mixed_surveys_are_never_presented_as_java_results() {
        let meta = format!(
            "seed=42 radius=64 sets={} valid=1 candidates=1 checks=15 mismatches=0",
            SETS.len()
        );
        let rows = "seed\tx\tz\tstructure\tpieces\tminX\tminY\tminZ\tmaxX\tmaxY\tmaxZ\tanchorX\tanchorY\tanchorZ\tfacing\n42\t-23\t-23\taeroscapes_reimagine:survey_camp\t1\t-359\t114\t-366\t-355\t123\t-362\t-357\t120\t-364\t2\n";
        let grids = "seed\tx\tz\tset\n42\t-23\t-23\taeroscapes_reimagine:island_stops\n";
        let result = Survey::parse(&meta, rows, grids).unwrap();
        assert_eq!(result.points[0].position, [-357, 120, -364]);
        assert!(
            Survey::parse(&meta, rows, &grids.replace("island_stops", "landing_decks")).is_err()
        );
        for bad in ["valid=2", "mismatches=1", "seed=1", "radius=10"] {
            let key = bad.split_once('=').unwrap().0;
            let old = meta
                .split_whitespace()
                .find(|f| f.starts_with(key))
                .unwrap();
            assert!(Survey::parse(&meta.replace(old, bad), rows, grids).is_err());
        }
    }
}
