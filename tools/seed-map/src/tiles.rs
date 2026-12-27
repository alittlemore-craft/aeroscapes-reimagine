//! Only the visible area is queued. A seed change drops the entire cache.
//! A moving viewport can reuse completed tiles, even at a different scale.
use crate::terrain::{Surface, Terrain};
use eframe::egui::Context;
use std::{
    collections::{HashMap, HashSet, VecDeque},
    sync::{Arc, Condvar, Mutex, mpsc},
    thread,
};

const SIDE: i32 = 16;
const CACHE_LIMIT: usize = 2400;

fn levels(step: i32) -> impl Iterator<Item = i32> {
    // Prefer more detailed data when stepping back out. Camera steps are powers of two.
    std::iter::once(step)
        .chain(std::iter::successors(Some(step / 2), |s| Some(s / 2)).take_while(|&s| s > 0))
        .chain(std::iter::successors(Some(step * 2), |s| Some(s * 2)).take_while(|&s| s <= 256))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
enum Layer {
    Map,
    Biomes(i32),
    Section,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
struct Key {
    x: i32,
    z: i32,
    step: i32,
    layer: Layer,
}

impl Key {
    fn at(x: i32, z: i32, step: i32, layer: Layer) -> Self {
        let span = step * SIDE;
        Self {
            x: x.div_euclid(span),
            z: z.div_euclid(span),
            step,
            layer,
        }
    }
    fn index(self, x: i32, z: i32) -> usize {
        let local = |p: i32| p.div_euclid(self.step).rem_euclid(SIDE);
        (local(z) * SIDE + local(x)) as usize
    }

    fn section(x: i32, z: i32, step: i32) -> Self {
        Self {
            x: x.div_euclid(SIDE * step),
            z,
            step,
            layer: Layer::Section,
        }
    }
    fn compute(self, world: &Terrain) -> Tile {
        if self.layer == Layer::Section {
            return Tile::Base(
                (0..SIDE)
                    .map(|i| world.column((self.x * SIDE + i) * self.step, self.z))
                    .collect(),
            );
        }
        let (x0, z0) = (self.x * SIDE * self.step, self.z * SIDE * self.step);
        if let Layer::Biomes(y) = self.layer {
            Tile::Biomes(world.biome_tile([x0, y, z0], self.step, SIDE))
        } else {
            Tile::Base(world.tile(x0, z0, self.step, SIDE))
        }
    }
}

enum Tile {
    Base(Vec<Vec<Surface>>),
    Biomes(Vec<&'static str>),
}

#[derive(Default)]
struct Queue {
    pending: VecDeque<(u64, Key, Arc<Terrain>)>,
    quit: bool,
}

struct ResultTile {
    epoch: u64,
    key: Key,
    data: Tile,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct View {
    pub bounds: [i32; 4],
    pub step: i32,
    pub biome: Option<i32>,
    pub section_z: i32,
}
impl View {
    pub fn biome_step(&self) -> i32 {
        if self.step <= 2 {
            self.step
        } else {
            self.step * 2
        }
    }
    fn keys(&self, step: i32, layer: Layer) -> Vec<Key> {
        let [x0, z0, x1, z1] = self.bounds;
        let a = Key::at(x0, z0, step, layer);
        let b = Key::at(x1, z1, step, layer);
        let mut keys = Vec::new();
        for z in a.z..=b.z {
            for x in a.x..=b.x {
                keys.push(Key { x, z, step, layer });
            }
        }
        keys.sort_by_key(|k| (2 * k.x - a.x - b.x).pow(2) + (2 * k.z - a.z - b.z).pow(2));
        keys
    }
    fn layers(&self) -> Vec<Key> {
        let mut keys = vec![];
        if (self.bounds[1]..=self.bounds[3]).contains(&self.section_z) {
            let start = Key::section(self.bounds[0], self.section_z, self.step);
            let end = Key::section(self.bounds[2], self.section_z, self.step);
            keys.extend((start.x..=end.x).map(|x| Key { x, ..start }));
        }
        let base = self.keys(self.step, Layer::Map);
        if let Some(y) = self.biome {
            // Refine the centre of both layers first, even while scrolling.
            let mut overlay = self.keys(self.biome_step(), Layer::Biomes(y)).into_iter();
            let rate = (self.biome_step() / self.step).pow(2) as usize;
            for group in base.chunks(rate) {
                keys.extend_from_slice(group);
                keys.extend(overlay.next());
            }
            keys.extend(overlay);
        } else {
            keys.extend(base);
        }
        keys
    }
}

pub struct Atlas {
    pub world: Arc<Terrain>,
    epoch: u64,
    cache: HashMap<Key, (u64, Tile)>,
    tick: u64,
    steps: u32,
    waiting: HashSet<Key>,
    target: usize,
    queue: Arc<(Mutex<Queue>, Condvar)>,
    rx: mpsc::Receiver<ResultTile>,
    view: Option<View>,
}
impl Atlas {
    pub fn new(seed: i64, ctx: Context) -> Self {
        let queue = Arc::new((Mutex::new(Queue::default()), Condvar::new()));
        let (tx, rx) = mpsc::channel();
        let count = thread::available_parallelism()
            .map_or(2, usize::from)
            .clamp(1, 3);
        for _ in 0..count {
            let q = queue.clone();
            let tx = tx.clone();
            let ctx = ctx.clone();
            thread::spawn(move || {
                loop {
                    let (lock, wake) = &*q;
                    let mut tasks = lock.lock().unwrap();
                    while tasks.pending.is_empty() && !tasks.quit {
                        tasks = wake.wait(tasks).unwrap();
                    }
                    if tasks.quit {
                        break;
                    }
                    let (epoch, key, world) = tasks.pending.pop_front().unwrap();
                    drop(tasks);
                    let data = key.compute(&world);
                    if tx.send(ResultTile { epoch, key, data }).is_err() {
                        break;
                    }
                    ctx.request_repaint();
                }
            });
        }
        Self {
            world: Arc::new(Terrain::new(seed)),
            epoch: 0,
            cache: HashMap::new(),
            tick: 0,
            steps: 0,
            waiting: HashSet::new(),
            target: 0,
            queue,
            rx,
            view: None,
        }
    }
    pub fn reset(&mut self, seed: i64) {
        self.epoch += 1;
        self.world = Arc::new(Terrain::new(seed));
        self.view = None;
        self.queue.0.lock().unwrap().pending.clear();
        self.cache.clear();
        self.steps = 0;
        self.waiting.clear();
        self.target = 0;
    }
    fn accept(&mut self, t: ResultTile) -> bool {
        if t.epoch != self.epoch {
            return false;
        }
        self.steps |= t.key.step as u32;
        self.cache.insert(t.key, (self.tick, t.data));
        self.waiting.remove(&t.key)
    }
    pub fn update(&mut self, view: View) -> bool {
        let mut changed = false;
        while let Ok(tile) = self.rx.try_recv() {
            changed |= self.accept(tile);
        }
        if self.view == Some(view) {
            return changed;
        }
        self.view = Some(view);
        self.tick += 1;
        let mut keys = view.layers();
        // Preview only uncovered parts. The previous scale already fills most zooms.
        let mut missing = HashSet::new();
        for k in &keys {
            if let Some((used, _)) = self.cache.get_mut(k) {
                *used = self.tick;
            } else if k.layer == Layer::Map {
                let x = k.x * SIDE * k.step;
                let z = k.z * SIDE * k.step;
                let covered = levels(k.step).any(|d| {
                    if self.steps & d as u32 == 0 {
                        return false;
                    }
                    let a = Key::at(x, z, d, Layer::Map);
                    let span = (k.step / d).max(1);
                    (0..span).all(|j| {
                        (0..span).all(|i| {
                            if let Some((used, _)) = self.cache.get_mut(&Key {
                                x: a.x + i,
                                z: a.z + j,
                                ..a
                            }) {
                                *used = self.tick;
                                true
                            } else {
                                false
                            }
                        })
                    })
                });
                if !covered {
                    missing.insert(Key::at(x, z, k.step * 8, Layer::Map));
                }
            }
        }
        if !missing.is_empty() {
            keys.splice(
                0..0,
                view.keys(view.step * 8, Layer::Map)
                    .into_iter()
                    .filter(|k| missing.contains(k)),
            );
        }
        if self.cache.len() > CACHE_LIMIT {
            let mut ages: Vec<_> = self
                .cache
                .iter()
                .map(|(key, (age, _))| (*age, *key))
                .collect();
            let count = ages.len() - CACHE_LIMIT;
            ages.select_nth_unstable_by_key(count, |t| t.0);
            for (_, key) in &ages[..count] {
                self.cache.remove(key);
            }
            self.steps = self.cache.keys().fold(0, |bits, k| bits | k.step as u32);
        }
        let mut q = self.queue.0.lock().unwrap();
        // Jobs taken by a worker stay in flight, even if the view moves.
        for (_, key, _) in q.pending.drain(..) {
            self.waiting.remove(&key);
        }
        self.target = keys.len();
        for key in keys {
            if !self.cache.contains_key(&key) && self.waiting.insert(key) {
                q.pending.push_back((self.epoch, key, self.world.clone()));
            }
        }
        self.queue.1.notify_all();
        true
    }
    pub fn progress(&self) -> (usize, usize) {
        (self.target.saturating_sub(self.waiting.len()), self.target)
    }
    fn lookup(&self, x: i32, z: i32, step: i32, layer: Layer) -> Option<(&Tile, usize)> {
        for d in levels(step) {
            if self.steps & d as u32 == 0 {
                continue;
            }
            let k = if layer == Layer::Section {
                Key::section(x, z, d)
            } else {
                Key::at(x, z, d, layer)
            };
            if let Some((_, tile)) = self.cache.get(&k) {
                let index = if layer == Layer::Section {
                    x.div_euclid(d).rem_euclid(SIDE) as usize
                } else {
                    k.index(x, z)
                };
                return Some((tile, index));
            }
        }
        None
    }
    pub fn sample(&self, x: i32, z: i32, step: i32) -> Option<&[Surface]> {
        let (Tile::Base(cols), i) = self.lookup(x, z, step, Layer::Map)? else {
            return None;
        };
        Some(&cols[i])
    }
    pub fn section(&self, x: i32, z: i32, step: i32) -> Option<&[Surface]> {
        let (Tile::Base(cols), i) = self.lookup(x, z, step, Layer::Section)? else {
            return None;
        };
        Some(&cols[i])
    }
    pub fn biome(&self, x: i32, z: i32, view: View) -> Option<&'static str> {
        let (Tile::Biomes(ids), i) =
            self.lookup(x, z, view.biome_step(), Layer::Biomes(view.biome?))?
        else {
            return None;
        };
        Some(ids[i])
    }
}

impl Drop for Atlas {
    fn drop(&mut self) {
        self.queue.0.lock().unwrap().quit = true;
        self.queue.1.notify_all();
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn reject_late_tiles_after_seed_change() {
        let mut atlas = Atlas::new(1, Context::default());
        let key = Key::at(-48, 0, 8, Layer::Map);
        let old = ResultTile {
            epoch: atlas.epoch,
            key,
            data: key.compute(&atlas.world),
        };
        atlas.reset(42);
        assert!(!atlas.accept(old));
        assert!(atlas.sample(-48, 0, 8).is_none());
        atlas.accept(ResultTile {
            epoch: atlas.epoch,
            key,
            data: key.compute(&atlas.world),
        });
        assert_eq!(atlas.sample(-48, 0, 8).unwrap()[1].y, 66);
    }
    #[test]
    fn section_uses_the_selected_z_even_between_samples() {
        let mut atlas = Atlas::new(42, Context::default());
        let view = View {
            bounds: [-128, 0, -8, 120],
            step: 8,
            biome: None,
            section_z: 101,
        };
        for key in view.layers() {
            atlas.accept(ResultTile {
                epoch: 0,
                key,
                data: key.compute(&atlas.world),
            });
        }
        for x in (-128..0).step_by(8) {
            assert_eq!(
                atlas.section(x, 101, 8).unwrap(),
                atlas.world.column(x, 101)
            );
        }
    }
    #[test]
    fn negative_tiles_meet_at_grid_boundaries() {
        let t = Terrain::new(42);
        for x in [-129, -128, -1, 0, 128] {
            let key = Key::at(x, -1, 8, Layer::Map);
            let Tile::Base(cols) = key.compute(&t) else {
                unreachable!()
            };
            assert_eq!(cols[key.index(x, -1)], t.column(x.div_euclid(8) * 8, -8));
        }
    }
    #[test]
    fn zoom_uses_finished_tiles_before_refinement() {
        let mut atlas = Atlas::new(42, Context::default());
        let key = Key::at(-48, 0, 8, Layer::Map);
        atlas.accept(ResultTile {
            epoch: 0,
            key,
            data: key.compute(&atlas.world),
        });
        for step in [4, 2, 1, 16] {
            assert_eq!(
                atlas.sample(-48, 0, step),
                Some(atlas.world.column(-48, 0).as_slice())
            );
        }
        assert!(atlas.sample(800, 0, 4).is_none());
    }

    #[test]
    fn biome_preview_is_limited_to_the_same_seed_and_height() {
        let mut atlas = Atlas::new(42, Context::default());
        let key = Key::at(-272, -296, 2, Layer::Biomes(64));
        atlas.accept(ResultTile {
            epoch: 0,
            key,
            data: key.compute(&atlas.world),
        });
        let mut view = View {
            bounds: [-272, -296, -256, -280],
            step: 1,
            biome: Some(64),
            section_z: -296,
        };
        assert_eq!(
            atlas.biome(-272, -296, view),
            Some(atlas.world.biome(-272, 64, -296))
        );
        view.biome = Some(63);
        assert!(atlas.biome(-272, -296, view).is_none());
        view.biome = Some(64);
        atlas.reset(1);
        assert!(atlas.biome(-272, -296, view).is_none());
    }
}
