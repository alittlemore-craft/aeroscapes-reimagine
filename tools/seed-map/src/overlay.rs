//! Background structure search. Only the latest viewport may publish markers.
use crate::{
    sites::{self, SETS},
    terrain::{Terrain, starts},
};
use eframe::egui::Context;
use std::{
    cmp::Reverse,
    collections::{BTreeMap, HashMap, VecDeque},
    sync::{
        Arc, Mutex,
        atomic::{AtomicU64, Ordering},
        mpsc,
    },
    thread,
    time::Instant,
};

#[derive(Clone, Copy, PartialEq, Eq, Default)]
pub enum Mode {
    #[default]
    Prediction,
    Grid,
    Survey,
}
impl Mode {
    pub fn includes(self, index: usize) -> bool {
        let entry = &SETS[index];
        match self {
            Self::Prediction => starts::supports(entry.id),
            Self::Grid => true,
            Self::Survey => true,
        }
    }
    pub fn label(self) -> &'static str {
        match self {
            Self::Prediction => "Прогноз",
            Self::Grid => "Сетка",
            Self::Survey => "Java",
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Marker {
    pub set: usize,
    pub x: i32,
    pub z: i32,
    pub start: Option<(&'static str, i32)>,
}

pub fn structure_name(id: &str) -> Option<&'static str> {
    Some(match id {
        "aeroscapes_reimagine:airborne_derelict" => "Брошенный дирижабль",
        "aeroscapes_reimagine:cargo_barge" => "Грузовая баржа",
        "aeroscapes_reimagine:cliff_skiff" => "Скальный катер",
        "aeroscapes_reimagine:fox_den" => "Лисье логово",
        "aeroscapes_reimagine:glasshouse_carrier" => "Оранжерейное судно",
        "aeroscapes_reimagine:island_dwelling" => "Одинокий дом",
        "aeroscapes_reimagine:landing_abandoned_depot" => "Заброшенный посадочный склад",
        "aeroscapes_reimagine:landing_bivouac" => "Посадочный бивак",
        "aeroscapes_reimagine:landing_cartography_shelter" => "Укрытие картографа",
        "aeroscapes_reimagine:landing_deck" => "Посадочный настил",
        "aeroscapes_reimagine:landing_field_kitchen" => "Полевая кухня",
        "aeroscapes_reimagine:landing_freight_stage" => "Грузовая площадка",
        "aeroscapes_reimagine:landing_pilot_shelter" => "Укрытие пилотов",
        "aeroscapes_reimagine:landing_repair_bay" => "Посадочная мастерская",
        "aeroscapes_reimagine:landing_rescue_cache" => "Спасательный тайник",
        "aeroscapes_reimagine:landing_signal_point" => "Сигнальный пост",
        "aeroscapes_reimagine:landing_water_stop" => "Посадочный водосбор",
        "aeroscapes_reimagine:mail_cutter" => "Почтовый каттер",
        "aeroscapes_reimagine:observation_balloon" => "Наблюдательный аэростат",
        "aeroscapes_reimagine:passenger_ferry" => "Пассажирский паром",
        "aeroscapes_reimagine:rescue_camp" => "Спасательный лагерь",
        "aeroscapes_reimagine:salvage_tug" => "Спасательный буксир",
        "aeroscapes_reimagine:survey_camp" => "Стоянка наблюдателей",
        "aeroscapes_reimagine:survey_catamaran" => "Разведывательный катамаран",
        "aeroscapes_reimagine:surviving_garden" => "Уцелевший сад",
        "aeroscapes_reimagine:tethered_airship" => "Пришвартованный дирижабль",
        "aeroscapes_reimagine:weather_ship" => "Метеорологическое судно",
        "cr_aero_structures:airballoon" => "Воздушный шар",
        "cr_aero_structures:airship" => "Дирижабль",
        "cr_aero_structures:pillager_airballoon" => "Шар разбойников",
        "cr_aero_structures:pillager_airship" => "Дирижабль разбойников",
        "feur_extension_desert:rock" => "Скала из песчаника",
        "feur_extension_desert:redrock" => "Скала из красного песчаника",
        "feur_extension_desert:old_house" => "Старый дом в пустыне",
        "feur_extension_jungle:lost_explorer" => "Заблудившийся исследователь",
        "feur_extension_jungle:old_house" => "Старый дом в джунглях",
        "feur_extension_jungle:tree_stump" => "Пень в джунглях",
        "formationsoverworld:bamboo_hut" => "Бамбуковая хижина",
        "formationsoverworld:fountain" => "Фонтан",
        "formationsoverworld:igloo" => "Иглу",
        "formationsoverworld:log_shelter" => "Укрытие из брёвен",
        "formationsoverworld:tiny_house" => "Крошечный дом",
        "formationsoverworld:tower_remnant" => "Остатки башни",
        "formationsoverworld:wagon" => "Повозка",
        "formationsoverworld:well" => "Колодец",
        "imst:terralith/yurt" => "Юрта",
        "mvs:cart" => "Телега",
        "mvs:medium_bamboo_cart" => "Бамбуковая телега",
        "mvs:pile" => "Куча припасов",
        "mvs:haystack" => "Стог сена",
        "mvs:acacia_log_pile" => "Поленница из акации",
        "mvs:birch_log_pile" => "Берёзовая поленница",
        "mvs:dark_oak_log_pile" => "Поленница из тёмного дуба",
        "mvs:jungle_log_pile" => "Поленница из тропического дерева",
        "mvs:oak_log_pile" => "Дубовая поленница",
        "mvs:spruce_log_pile" => "Еловая поленница",
        "mvs:fire_camp" => "Стоянка с костром",
        "mvs:shed" => "Сарай",
        "mvs:small_well" => "Малый колодец",
        "mvs:desert_pump" => "Пустынный насос",
        "mvs:snowy_dog_hut" => "Заснеженная будка",
        "mvs:statue_ruins" => "Развалины статуи",
        "mvs:small_ruin" => "Малые руины",
        "minecraft:mineshaft" => "Заброшенная шахта",
        "minecraft:mineshaft_mesa" => "Шахта в пустошах",
        _ => return None,
    })
}

impl Marker {
    pub fn title(self) -> String {
        let name = SETS[self.set].name;
        match self.start {
            None => format!("Чанк · {name}"),
            Some((id, y)) => {
                let short = structure_name(id).unwrap_or_else(|| {
                    if SETS[self.set].members.len() == 1 {
                        name
                    } else {
                        id.split_once(':').unwrap().1
                    }
                });
                if id == "minecraft:buried_treasure" {
                    return format!("{short} · высота сундука неизвестна");
                }
                format!("{short} · старт на Y {y}")
            }
        }
    }
    pub fn visible(self, [x0, z0, x1, z1]: [i32; 4]) -> bool {
        (x0..=x1).contains(&self.x) && (z0..=z1).contains(&self.z)
    }
}

#[derive(Clone, PartialEq)]
struct Query {
    seed: i64,
    mode: Mode,
    enabled: [bool; SETS.len()],
    bounds: [i32; 4],
}
// Locate positions can cross chunk boundaries. Keep the originating chunk as the identity.
type Key = (usize, i32, i32);
fn key(site: sites::Site) -> Key {
    (site.set, site.x >> 4, site.z >> 4)
}

#[derive(Default)]
struct Cache {
    entries: HashMap<Key, Option<Marker>>,
    order: VecDeque<Key>,
}
impl Cache {
    fn insert(&mut self, id: Key, marker: Option<Marker>) {
        if self.entries.insert(id, marker).is_none() {
            self.order.push_back(id);
            if self.order.len() > 65_536 {
                self.entries.remove(&self.order.pop_front().unwrap());
            }
        }
    }
}

struct Search {
    center: [i32; 2],
    margins: [i32; SETS.len()],
    tiles: Vec<[i32; 4]>,
    sites: Vec<sites::Site>,
}

impl Search {
    fn new(q: &Query) -> Self {
        // Enumerate small, disjoint areas on demand, even at minimum zoom.
        const SIDE: i32 = 768;
        let [x0, z0, x1, z1] = q.bounds;
        let margins = std::array::from_fn(|i| {
            if q.enabled[i] {
                starts::margin(SETS[i].id)
            } else {
                0
            }
        });
        let margin = margins.iter().copied().max().unwrap_or(0);
        let cx = (x0 + x1) / 2;
        let cz = (z0 + z1) / 2;
        let axis = |lo: i32, center: i32, hi: i32| {
            let origin = center - SIDE / 2;
            let first = (lo - margin - origin).div_euclid(SIDE);
            let last = (hi + margin - origin).div_euclid(SIDE);
            (first..=last).map(move |i| {
                let start = origin + i * SIDE;
                (start.max(lo - margin), (start + SIDE - 1).min(hi + margin))
            })
        };
        let mut tiles = Vec::new();
        for (a, b) in axis(x0, cx, x1) {
            for (c, d) in axis(z0, cz, z1) {
                tiles.push([a, c, b, d]);
            }
        }
        tiles.sort_unstable_by_key(|&[a, b, c, d]| {
            Reverse(cx.abs_diff((a + c) / 2) + cz.abs_diff((b + d) / 2))
        });
        Self {
            center: [cx, cz],
            margins,
            tiles,
            sites: Vec::new(),
        }
    }

    fn next(&mut self, q: &Query, cancelled: impl Fn() -> bool) -> Option<sites::Site> {
        let [cx, cz] = self.center;
        let [x0, z0, x1, z1] = q.bounds;
        while !cancelled() {
            if let Some(s) = self.sites.pop() {
                return Some(s);
            }
            self.sites = sites::candidates(q.seed, self.tiles.pop()?, &q.enabled);
            self.sites.retain(|s| {
                let m = self.margins[s.set];
                (x0 - m..=x1 + m).contains(&s.x) && (z0 - m..=z1 + m).contains(&s.z)
            });
            self.sites
                .sort_unstable_by_key(|s| Reverse(s.x.abs_diff(cx) + s.z.abs_diff(cz)));
        }
        None
    }
}

struct Job {
    serial: u64,
    query: Query,
    world: Arc<Terrain>,
    search: Mutex<Option<Search>>,
    cache: Arc<Mutex<Cache>>,
}
struct Batch {
    serial: u64,
    points: Vec<(Key, Marker)>,
    done: bool,
}

impl Job {
    fn predict(&self, site: sites::Site) -> Option<Marker> {
        let id = key(site);
        if let Some(hit) = self.cache.lock().unwrap().entries.get(&id) {
            return *hit;
        }
        let marker = starts::predict(&self.world, site).map(|(id, [x, y, z])| Marker {
            set: site.set,
            x,
            z,
            start: Some((id, y)),
        });
        self.cache.lock().unwrap().insert(id, marker);
        marker
    }

    fn run(&self, current: &AtomicU64, tx: &mpsc::Sender<Batch>, ctx: &Context) {
        let cancelled = || current.load(Ordering::Relaxed) != self.serial;
        let send = |points, done| {
            if !cancelled()
                && tx
                    .send(Batch {
                        serial: self.serial,
                        points,
                        done,
                    })
                    .is_ok()
            {
                ctx.request_repaint();
            }
        };
        if cancelled() {
            return;
        }
        let q = &self.query;
        if q.mode == Mode::Grid {
            let points = sites::candidates(q.seed, q.bounds, &q.enabled)
                .into_iter()
                .map(|s| {
                    (
                        key(s),
                        Marker {
                            set: s.set,
                            x: s.x,
                            z: s.z,
                            start: None,
                        },
                    )
                })
                .collect();
            send(points, true);
            return;
        }

        let mut points = Vec::new();
        let mut sent: Option<Instant> = None;
        while !cancelled() {
            let site = self
                .search
                .lock()
                .unwrap()
                .get_or_insert_with(|| Search::new(q))
                .next(q, cancelled);
            let Some(site) = site else { break };
            if let Some(m) = self.predict(site)
                && m.visible(q.bounds)
            {
                points.push((key(site), m));
            }
            if !points.is_empty() && sent.is_none_or(|t| t.elapsed().as_millis() >= 25) {
                send(std::mem::take(&mut points), false);
                sent = Some(Instant::now());
            }
        }
        send(points, true);
    }
}

pub struct Overlay {
    last: Option<Query>,
    serial: Arc<AtomicU64>,
    jobs: Vec<mpsc::Sender<Arc<Job>>>,
    batches: mpsc::Receiver<Batch>,
    pending: usize,
    cache: Arc<Mutex<Cache>>,
    shown: BTreeMap<Key, Marker>,
    pub points: Vec<Marker>,
    pub busy: bool,
}
impl Overlay {
    pub fn new(ctx: Context) -> Self {
        let (tx, batches) = mpsc::channel();
        let serial = Arc::new(AtomicU64::new(0));
        let threads = thread::available_parallelism()
            .map_or(1, usize::from)
            .saturating_sub(3)
            .clamp(1, 6);
        let mut jobs = Vec::new();
        for _ in 0..threads {
            let (sender, rx) = mpsc::channel::<Arc<Job>>();
            let current = serial.clone();
            let tx = tx.clone();
            let ctx = ctx.clone();
            thread::spawn(move || {
                for job in rx {
                    job.run(&current, &tx, &ctx);
                }
            });
            jobs.push(sender);
        }
        Self {
            last: None,
            serial,
            jobs,
            batches,
            pending: 0,
            cache: Default::default(),
            shown: BTreeMap::new(),
            points: Vec::new(),
            busy: false,
        }
    }
    pub fn clear(&mut self) {
        if self.last.take().is_some() {
            self.serial.fetch_add(1, Ordering::Relaxed);
            self.points.clear();
            self.shown.clear();
            self.pending = 0;
            self.busy = false;
        }
    }

    fn accept(&mut self, batch: Batch) {
        if batch.serial != self.serial.load(Ordering::Relaxed) {
            return;
        }
        if batch.done {
            self.pending -= 1;
            self.busy = self.pending != 0;
        }
        if self.last.as_ref().is_some_and(|q| q.mode == Mode::Grid) {
            self.points.extend(batch.points.into_iter().map(|(_, m)| m));
            return;
        }
        for (id, m) in batch.points {
            if self.shown.insert(id, m).is_none() {
                self.points.push(m);
            }
        }
        if !self.busy {
            self.points.clear();
            self.points.extend(self.shown.values().copied());
        }
    }

    pub fn update(
        &mut self,
        seed: i64,
        mode: Mode,
        enabled: &[bool; SETS.len()],
        bounds: [i32; 4],
        world: &Arc<Terrain>,
        survey: Option<&crate::survey::Survey>,
    ) {
        let q = Query {
            seed,
            mode,
            bounds,
            enabled: std::array::from_fn(|i| enabled[i] && mode.includes(i)),
        };
        if self.last.as_ref() != Some(&q) {
            let serial = self.serial.fetch_add(1, Ordering::Relaxed) + 1;
            if self.last.as_ref().is_none_or(|old| old.seed != seed) {
                self.cache = Default::default();
                self.shown.clear();
            }
            self.points.clear();
            self.shown
                .retain(|_, m| mode == Mode::Prediction && q.enabled[m.set] && m.visible(bounds));
            self.points.extend(self.shown.values().copied());
            self.pending = 0;
            if mode == Mode::Survey {
                if let Some(s) = survey
                    && s.seed == q.seed
                {
                    self.points.extend(
                        s.points
                            .iter()
                            .map(|s| {
                                let [x, y, z] = s.position;
                                Marker {
                                    set: s.set,
                                    x,
                                    z,
                                    start: Some((s.id, y)),
                                }
                            })
                            .filter(|m| q.enabled[m.set] && m.visible(bounds)),
                    );
                }
            } else if q.enabled.contains(&true) {
                let job = Arc::new(Job {
                    serial,
                    query: q.clone(),
                    world: world.clone(),
                    search: Mutex::new(None),
                    cache: self.cache.clone(),
                });
                let workers = if mode == Mode::Grid {
                    1
                } else {
                    self.jobs.len()
                };
                self.pending = self.jobs[..workers]
                    .iter()
                    .filter(|sender| sender.send(job.clone()).is_ok())
                    .count();
            }
            self.busy = self.pending > 0;
            self.last = Some(q);
        }
        while let Ok(batch) = self.batches.try_recv() {
            self.accept(batch);
        }
    }
}
impl Drop for Overlay {
    fn drop(&mut self) {
        self.clear()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn finish(overlay: &mut Overlay) {
        while overlay.busy {
            let batch = overlay.batches.recv().unwrap();
            overlay.accept(batch);
        }
    }

    #[test]
    fn latest_query_wins_and_finds_an_anchor_when_chunk_center_is_outside() {
        let mut overlay = Overlay::new(Context::default());
        let mut flags = [false; SETS.len()];
        flags[0] = true;
        overlay.update(
            1,
            Mode::Grid,
            &flags,
            [-1024, -1024, 1024, 1024],
            &Arc::new(Terrain::new(1)),
            None,
        );
        let world = Arc::new(Terrain::new(42));
        let bounds = [-357, -364, -357, -364];
        overlay.update(42, Mode::Prediction, &flags, bounds, &world, None);
        finish(&mut overlay);
        let camp = Marker {
            set: 0,
            x: -357,
            z: -364,
            start: Some(("aeroscapes_reimagine:survey_camp", 120)),
        };
        assert_eq!(overlay.points, [camp]);

        let serial = overlay.serial.load(Ordering::Relaxed);
        let wider = [-370, -375, -352, -358];
        overlay.update(42, Mode::Prediction, &flags, wider, &world, None);
        assert_eq!(overlay.points, [camp]);
        overlay.accept(Batch {
            serial,
            points: vec![((0, 0, 0), Marker { x: 8, ..camp })],
            done: true,
        });
        finish(&mut overlay);
        assert_eq!(overlay.points, [camp]);
        overlay.update(42, Mode::Prediction, &flags, bounds, &world, None);
        assert_eq!(overlay.points, [camp]);
        flags[0] = false;
        overlay.update(42, Mode::Prediction, &flags, bounds, &world, None);
        assert!(overlay.points.is_empty());
        assert!(!overlay.busy);
        flags[0] = true;
        overlay.update(42, Mode::Prediction, &flags, bounds, &world, None);
        finish(&mut overlay);
        assert_eq!(overlay.points, [camp]);
        overlay.update(42, Mode::Grid, &flags, bounds, &world, None);
        finish(&mut overlay);
        assert!(overlay.points.is_empty());
    }

    #[test]
    fn completion_order_does_not_change_or_duplicate_markers() {
        let a = Marker {
            set: 0,
            x: 11,
            z: 8,
            start: Some(("aeroscapes_reimagine:survey_camp", 120)),
        };
        let b = Marker { x: 23, ..a };
        for order in [[0, 1], [1, 0]] {
            let mut overlay = Overlay::new(Context::default());
            overlay.pending = 2;
            overlay.busy = true;
            let sites = [((0, 0, 0), a), ((0, 1, 0), b)];
            for i in order {
                overlay.accept(Batch {
                    serial: 0,
                    points: vec![sites[i], sites[1]],
                    done: true,
                });
            }
            assert_eq!(overlay.points, [a, b]);
            assert!(!overlay.busy);
        }
    }

    #[test]
    fn tiled_search_matches_whole_grid_without_duplicates() {
        let q = Query {
            seed: -7123,
            mode: Mode::Prediction,
            enabled: std::array::from_fn(|i| {
                i == 0 || SETS[i].id.ends_with(":surface_discoveries")
            }),
            bounds: [-1090, -820, 922, 1170],
        };
        let mut search = Search::new(&q);
        let mut got = Vec::new();
        while let Some(site) = search.next(&q, || false) {
            got.push(key(site));
        }
        let [x0, z0, x1, z1] = q.bounds;
        let mut expected = Vec::new();
        for (i, set) in SETS.iter().enumerate().filter(|(i, _)| q.enabled[*i]) {
            let m = starts::margin(set.id);
            let mut only = [false; SETS.len()];
            only[i] = true;
            let area = [x0 - m, z0 - m, x1 + m, z1 + m];
            expected.extend(sites::candidates(q.seed, area, &only).into_iter().map(key));
        }
        got.sort_unstable();
        expected.sort_unstable();
        assert!(!got.is_empty());
        assert_eq!(got, expected);
    }
}
