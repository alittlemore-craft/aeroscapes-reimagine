use crate::{
    App, FIRST,
    map::*,
    overlay::{Marker, Mode},
    seed,
    tiles::View,
    widgets::*,
};
use eframe::egui::*;

const MILK: Color32 = Color32::from_rgb(236, 246, 241);
const AXIS: Color32 = Color32::from_rgb(158, 190, 198);
const GRID: Color32 = Color32::from_rgba_premultiplied(24, 24, 24, 24);
const DARK: Color32 = Color32::from_rgb(10, 29, 40);
const MINT: Color32 = Color32::from_rgb(124, 228, 195);

#[derive(Default)]
pub struct Scene {
    texture: Option<TextureHandle>,
    filter: Option<Filter>,
}

fn label(p: &Painter, at: Pos2, align: Align2, s: impl ToString, size: f32, c: Color32) {
    p.text(at, align, s, title(size), c);
}

fn chip(
    p: &Painter,
    point: Pos2,
    txt: &str,
    color: Color32,
    mut avoid: impl Iterator<Item = Pos2>,
) {
    let mut bounds = p.clip_rect().shrink(5.);
    let g = p.layout(
        txt.into(),
        title(12.),
        color,
        (bounds.width() - 18.).max(1.),
    );
    let size = g.size() + vec2(18., 10.);
    bounds.min.y += if point.x + size.x > bounds.right() - 55. {
        89.
    } else {
        51.
    };
    bounds.max.y -= 43.;
    let pos = pos2(
        point
            .x
            .clamp(bounds.left(), (bounds.right() - size.x).max(bounds.left())),
        point
            .y
            .clamp(bounds.top(), (bounds.bottom() - size.y).max(bounds.top())),
    );
    let rect = Rect::from_min_size(pos, size);
    if avoid.any(|m| rect.expand(7.).contains(m)) {
        return;
    }
    p.rect_filled(rect, 6, DARK);
    p.galley(pos + vec2(9., 5.), g, color);
}

fn point(p: &Painter, at: Pos2, radius: f32) {
    p.circle_stroke(at, radius, Stroke::new(4.0_f32, DARK));
    p.circle_stroke(at, radius, Stroke::new(2.0_f32, Color32::WHITE));
    p.circle_filled(at, 2.7, Color32::WHITE);
}

fn grid(p: &Painter, rect: Rect, cam: Camera, view: View) {
    let [x0, z0, x1, z1] = view.bounds;
    let mut d = 8;
    while cam.scale * (d as f32) < 106. {
        d *= 2;
    }
    for x in x0.div_euclid(d)..=x1.div_euclid(d) {
        let px = cam.screen(rect, x * d, 0).x;
        p.vline(px, rect.y_range(), Stroke::new(1.0_f32, GRID));
        if px > rect.left() + 36. && px < rect.right() - 38. {
            p.rect_filled(
                Rect::from_center_size(pos2(px, rect.bottom() - 59.), vec2(64., 17.)),
                4,
                Color32::from_black_alpha(106),
            );
            label(
                p,
                pos2(px, rect.bottom() - 52.),
                Align2::CENTER_BOTTOM,
                format!("X {}", x * d),
                11.,
                AXIS,
            );
        }
    }
    for z in z0.div_euclid(d)..=z1.div_euclid(d) {
        let py = cam.screen(rect, 0, z * d).y;
        p.hline(rect.x_range(), py, Stroke::new(1.0_f32, GRID));
        if py > rect.top() + 70. && py < rect.bottom() - 58. {
            p.rect_filled(
                Rect::from_center_size(pos2(rect.left() + 37., py - 10.), vec2(66., 17.)),
                4,
                Color32::from_black_alpha(106),
            );
            label(
                p,
                pos2(rect.left() + 10., py - 3.),
                Align2::LEFT_BOTTOM,
                format!("Z {}", z * d),
                11.,
                AXIS,
            );
        }
    }
}

fn legend(p: &Painter, rect: Rect, cam: Camera, f: Filter) {
    let at = rect.left_bottom() + vec2(19., -22.);
    let w = (rect.width() * 0.32).clamp(100., 216.);
    let x = rect.right() - w - 30.;
    let y = at.y;
    let area = Rect::from_min_size(pos2(x - 16., y - 20.), vec2(w + 30., 38.));
    p.rect_filled(area, 7, DARK);
    let mut d = 1;
    while (d as f32) * cam.scale < 55. {
        d *= 2;
    }
    let len = d as f32 * cam.scale;
    let a = at + vec2(0., 5.);
    p.rect_filled(
        Rect::from_min_size(at - vec2(10., 21.), vec2(len.max(70.) + 20., 38.)),
        7,
        DARK,
    );
    label(
        p,
        at - vec2(0., 2.),
        Align2::LEFT_BOTTOM,
        format!("{d} бл."),
        11.,
        MILK,
    );
    p.hline(a.x..=a.x + len, a.y, Stroke::new(1.5_f32, MILK));
    for x in [a.x, a.x + len] {
        p.vline(x, a.y - 4. ..=a.y + 1., Stroke::new(1.5_f32, MILK));
    }
    if f.layers {
        for (i, c) in LAYERS.iter().enumerate() {
            let x = x + i as f32 * w / 4.;
            p.circle_filled(pos2(x + 3., y), 4., *c);
            label(
                p,
                pos2(x + 12., y),
                Align2::LEFT_CENTER,
                ["1", "2", "3", "4+"][i],
                12.,
                MILK,
            );
        }
    } else {
        for i in 0..100 {
            p.rect_filled(
                Rect::from_min_size(
                    pos2(x + w * i as f32 / 100., y - 10.),
                    vec2(w / 100. + 0.5, 6.),
                ),
                0,
                elevation(LOW + i * 512 / 100),
            );
        }
        for (t, n) in [(0., LOW), (0.5, 128), (1., HIGH)] {
            label(
                p,
                pos2(x + w * t, y + 6.),
                Align2::CENTER_CENTER,
                n,
                11.,
                AXIS,
            );
        }
    }
}

fn over_controls(r: Rect, p: Pos2) -> bool {
    let offset = p - r.min;
    let right = r.right() - p.x;
    (offset.y < 54. && (offset.x < 192. || right < 163.))
        || (offset.y < 98. && right < 60.)
        || (r.bottom() - p.y < 45. && (offset.x < 145. || right < 270.))
}

fn markers(
    p: &Painter,
    rect: Rect,
    cam: Camera,
    sites: &[Marker],
    mouse: Option<Pos2>,
) -> (Option<Marker>, usize) {
    let mut drawn = 0;
    let mut nearest = None;
    let mut dist = 10.;
    let radius = (cam.scale * 8.).clamp(if sites.len() > 500 { 2. } else { 4.5 }, 6.);
    for &s in sites {
        let at = cam.screen(rect, s.x, s.z);
        if !rect.contains(at) || over_controls(rect, at) {
            continue;
        }
        if let Some(m) = mouse
            && m.distance(at) < dist
        {
            nearest = Some(s);
            dist = m.distance(at);
        }
        drawn += 1;
        let vertices = vec![
            at + vec2(-radius, 0.),
            at + vec2(0., -radius),
            at + vec2(radius, 0.),
            at + vec2(0., radius),
        ];
        p.add(Shape::convex_polygon(
            vertices,
            MARK,
            Stroke::new(1.4_f32, DARK),
        ));
    }
    (nearest, drawn)
}

impl App {
    fn render(&mut self, ui: &Ui, rect: Rect, view: View) {
        let updated = self.atlas.update(view);
        if updated || self.scene.filter != Some(self.filter) {
            let image = raster(&self.atlas, view, self.filter);
            self.scene.filter = Some(self.filter);
            if let Some(tex) = &mut self.scene.texture {
                tex.set(image, TextureOptions::NEAREST);
            } else {
                self.scene.texture = Some(ui.ctx().load_texture(
                    "islands",
                    image,
                    TextureOptions::NEAREST,
                ));
            }
        }
        let p = ui.painter_at(rect);
        if let Some(tex) = &self.scene.texture {
            let [x, z, _, _] = view.bounds;
            let size = self.camera.scale * view.step as f32;
            let at = self.camera.screen(rect, x, z) - Vec2::splat(size * 0.5);
            p.image(
                tex.id(),
                Rect::from_min_size(at, tex.size_vec2() * size),
                Rect::from_min_max(Pos2::ZERO, pos2(1., 1.)),
                Color32::WHITE,
            );
        }
        grid(&p, rect, self.camera, view);
    }
    fn status(&self, ui: &Ui, r: Rect, view: View, drawn: usize) {
        let p = ui.painter_at(r);
        p.rect_filled(r, 0, DARK);
        let (done, total) = self.atlas.progress();
        let y = r.center().y;
        let busy = done < total;
        let c = if busy || self.overlay.busy {
            MARK
        } else {
            MINT
        };
        if busy {
            p.hline(
                r.left()..=r.left() + r.width() * done as f32 / total as f32,
                r.top(),
                Stroke::new(3.0_f32, MINT),
            );
        }
        p.circle_filled(pos2(r.left() + 20., y), 3.5, c);
        let status = if busy {
            format!("Расчёт  {}%", 100 * done / total)
        } else if self.overlay.busy {
            "Поиск структур".into()
        } else {
            "Готово".into()
        };
        label(
            &p,
            pos2(r.left() + 31., y),
            Align2::LEFT_CENTER,
            format!("{status}    ·    Шаг {} бл.", view.step),
            12.,
            AXIS,
        );
        let seed = if seed::parse(&self.input) != Some(self.seed) {
            format!("На карте сид {}  ·  ввод не применён", self.seed)
        } else {
            format!("Сид {}", self.seed)
        };
        label(
            &p,
            pos2(r.right() - 18., y),
            Align2::RIGHT_CENTER,
            seed,
            12.,
            MILK,
        );
        if self.structures
            && (r.width() > 810.
                || (r.width() >= 530. && seed::parse(&self.input) == Some(self.seed)))
        {
            label(
                &p,
                r.center(),
                Align2::CENTER_CENTER,
                format!(
                    "{}  ·  {}{}",
                    self.mode_sites.label(),
                    if drawn < self.overlay.points.len() {
                        format!("видно {drawn} из {}", self.overlay.points.len())
                    } else {
                        drawn.to_string()
                    },
                    if self.overlay.busy { "…" } else { "" }
                ),
                12.,
                MARK,
            );
        }
    }
    fn section(&mut self, ui: &mut Ui, r: Rect, view: View) {
        let p = ui.painter_at(r);
        let response = ui.interact(r, Id::new("profile"), Sense::click());
        let [cx, cz] = self.cursor;
        let d = view.step;
        let z = cz;
        let sx = self.camera.screen(r, cx, cz).x;
        let within = (view.bounds[1]..=view.bounds[3]).contains(&z);
        let selected = within && r.x_range().contains(sx);
        let left = selected && sx < r.left() + 220.;
        let right = selected && sx > r.right() - 197.;
        p.rect_filled(r, 0, Color32::from_rgb(18, 44, 57));
        p.hline(
            r.x_range(),
            r.top(),
            Stroke::new(1.0_f32, Color32::from_white_alpha(34)),
        );
        label(
            &p,
            r.left_top()
                + vec2(
                    if left {
                        (sx - r.left()).max(46.) + 55.
                    } else {
                        18.
                    },
                    15.,
                ),
            Align2::LEFT_CENTER,
            format!("Разрез по X   ·   Z {z}"),
            13.,
            MILK,
        );
        if !right && (!left || r.width() > 600.) {
            label(
                &p,
                r.right_top() + vec2(-16., 15.),
                Align2::RIGHT_CENTER,
                "Уровни поверхности",
                12.,
                AXIS,
            );
        }
        if !within {
            label(
                &p,
                r.center(),
                Align2::CENTER_CENTER,
                "Выбранная точка за краем карты. Нажмите «Найти».",
                13.,
                AXIS,
            );
            return;
        }
        let y = |level: i32| r.bottom() - 12. - (level - LOW) as f32 / 512. * (r.height() - 45.);
        if self.mode != super::HeightMode::All {
            p.rect_filled(
                Rect::from_min_max(
                    pos2(r.left(), y(self.filter.high)),
                    pos2(r.right(), y(self.filter.low) + 1.),
                ),
                0,
                Color32::from_rgba_unmultiplied(97, 210, 171, 36),
            );
        }
        for n in [-64, 128, 320] {
            p.hline(r.x_range(), y(n), Stroke::new(1.0_f32, GRID));
        }
        let dx = (d as f32 * self.camera.scale).max(2.);
        for x in (view.bounds[0]..=view.bounds[2]).step_by(d as usize) {
            if let Some(levels) = self.atlas.section(x, z, d) {
                let sx = self.camera.screen(r, x, z).x;
                let count = levels.iter().filter(|&&s| self.filter.contains(s)).count();
                for &s in levels {
                    let active = self.filter.contains(s) && (!self.filter.overlap || count > 1);
                    let color = if active {
                        surface_color(s)
                    } else {
                        Color32::from_rgb(71, 100, 111)
                    };
                    p.rect_filled(
                        Rect::from_center_size(
                            pos2(sx, y(s.y)),
                            vec2(dx + 0.2, if active { 3.5 } else { 2. }),
                        ),
                        0,
                        color,
                    );
                }
            }
        }
        if selected {
            p.vline(
                sx,
                r.top() + 28. ..=r.bottom() - 4.,
                Stroke::new(1.0_f32, MILK),
            );
            let col = self.atlas.world.column(cx, z);
            let n = col.iter().filter(|&&s| self.filter.contains(s)).count();
            for s in col {
                if self.filter.contains(s) && (!self.filter.overlap || n > 1) {
                    let dot = pos2(sx, y(s.y));
                    p.circle_filled(dot, 4.1, MILK);
                    p.circle_filled(dot, 2.6, surface_color(s));
                }
            }
            if r.width() >= 410. {
                label(
                    &p,
                    pos2(sx.clamp(r.left() + 46., r.right() - 46.), r.top() + 15.),
                    Align2::CENTER_CENTER,
                    format!("X {cx}"),
                    12.,
                    MINT,
                );
            }
        }
        let axis = if sx < r.left() + 60. {
            r.right() - 28.
        } else {
            r.left() + 28.
        };
        for n in [-64, 128, 320] {
            p.rect_filled(
                Rect::from_center_size(pos2(axis, y(n)), vec2(49., 15.)),
                3,
                DARK,
            );
            label(
                &p,
                pos2(axis, y(n)),
                Align2::CENTER_CENTER,
                format!("Y {n}"),
                11.,
                AXIS,
            );
        }
        if response.clicked()
            && let Some(pos) = response.interact_pointer_pos()
        {
            self.select([self.camera.world(r, pos)[0], z]);
        }
    }
    fn map_controls(&mut self, ui: &mut Ui, r: Rect) {
        let left = r.left_top() + vec2(16., 16.);
        let item = |x: f32, y: f32, w: f32| Rect::from_min_size(pos2(x, y), vec2(w, 33.));
        for (i, txt) in ["Высота", "Ярусы"].into_iter().enumerate() {
            let active = self.filter.layers == (i == 1);
            let bg = if active { MINT } else { DARK };
            let c = if active { DARK } else { MILK };
            if ui
                .put(
                    item(left.x + i as f32 * 86., left.y, 82.),
                    Button::new(bold(txt, 13.).color(c))
                        .fill(bg)
                        .stroke(Stroke::NONE),
                )
                .clicked()
            {
                self.filter.layers = i == 1;
            }
        }
        let right = r.right() - 52.;
        for (i, (txt, factor)) in [("+", 1.5), ("−", 1. / 1.5)].into_iter().enumerate() {
            if ui
                .put(
                    item(right, left.y + 38. * i as f32, 36.),
                    Button::new(bold(txt, 21.).color(MILK))
                        .fill(DARK)
                        .stroke(Stroke::NONE),
                )
                .clicked()
            {
                self.camera.zoom(r, r.center(), factor);
            }
        }
        if ui
            .put(
                item(right - 104., left.y, 98.),
                Button::new(bold("К началу", 13.).color(MILK))
                    .fill(DARK)
                    .stroke(Stroke::NONE),
            )
            .clicked()
        {
            self.camera = Camera::default();
            self.select(FIRST);
        }
    }
    pub fn chart(&mut self, ui: &mut Ui) {
        let area = ui.max_rect();
        let footer = Rect::from_min_max(area.left_bottom() - vec2(0., 34.), area.max);
        let profile = Rect::from_min_max(
            footer.min - vec2(0., (area.height() * 0.205).clamp(115., 172.)),
            footer.right_top(),
        );
        let r = Rect::from_min_max(area.min, profile.right_top());
        let response = ui.interact(r, Id::new("islands"), Sense::click_and_drag());
        let mouse = response.hover_pos().filter(|&m| !over_controls(r, m));
        if response.dragged() {
            let delta = response.drag_delta() / self.camera.scale;
            self.camera.pan(
                self.camera.x - delta.x as f64,
                self.camera.z - delta.y as f64,
            );
        }
        if let Some(pos) = mouse {
            let factor = ui.input(|i| (i.smooth_scroll_delta.y * 0.004).exp() * i.zoom_delta());
            self.camera.zoom(r, pos, factor);
        }
        self.camera.zoom(r, r.center(), 1.);
        let view = self
            .camera
            .view(r, self.biome.then_some(self.slice), self.cursor[1]);
        self.render(ui, r, view);
        let painter = ui.painter_at(r);
        let [x, z] = self.cursor;
        let at = self.camera.screen(r, x, z);
        let visible = r.contains(at) && !over_controls(r, at);
        if visible {
            let near = self.structures
                && self.overlay.points.iter().any(|m| {
                    (m.x != x || m.z != z)
                        && self.camera.screen(r, m.x, m.z).distance_sq(at) < 16. * 16.
                });
            point(&painter, at, if near { 5. } else { 8. });
        }
        let mut hit = None;
        let mut drawn = 0;
        if self.structures {
            let [x0, z0] = self.camera.world(r, r.min);
            let [x1, z1] = self.camera.world(r, r.max);
            let bounds = [x0, z0, x1, z1];
            self.overlay.update(
                self.seed,
                self.mode_sites,
                &self.enabled,
                bounds,
                &self.atlas.world,
                self.survey.as_ref(),
            );
            if self.mode_sites == Mode::Survey
                && let Some(s) = &self.survey
            {
                let limit = s.radius * 16;
                let zone = Rect::from_two_pos(
                    self.camera.screen(r, -limit, -limit),
                    self.camera.screen(r, limit, limit),
                );
                painter.rect_stroke(zone, 0, Stroke::new(1.0_f32, MINT), StrokeKind::Inside);
            }
            (hit, drawn) = markers(&painter, r, self.camera, &self.overlay.points, mouse);
        } else {
            self.overlay.clear();
        }
        legend(&painter, r, self.camera, self.filter);
        if response.clicked()
            && let Some(p) = mouse
        {
            self.select(hit.map_or_else(|| self.camera.world(r, p), |s| [s.x, s.z]));
        }
        if visible && mouse.is_none_or(|m| m.distance(at) > 96.) {
            let text = self.filter.label(&self.atlas.world.column(x, z));
            if !text.is_empty() {
                let avoid = self
                    .overlay
                    .points
                    .iter()
                    .map(|s| self.camera.screen(r, s.x, s.z));
                chip(
                    &painter,
                    at + vec2(13., -13.),
                    &format!("Y {text}"),
                    MILK,
                    avoid,
                );
            }
        }
        if let Some(m) = mouse
            && !response.dragged()
        {
            let text = if let Some(site) = hit {
                let names = self
                    .overlay
                    .points
                    .iter()
                    .filter(|s| s.x == site.x && s.z == site.z)
                    .map(|s| s.title())
                    .collect::<Vec<_>>();
                format!(
                    "{} · {}  ·  X {}  Z {}",
                    self.mode_sites.label(),
                    names.join(" / "),
                    site.x,
                    site.z
                )
            } else {
                let [a, b] = self.camera.world(r, m);
                if let Some(y) = view.biome {
                    let name = self.atlas.world.biome(a, y, b);
                    format!("X {a}   Y {y}   Z {b}   ·   {name}")
                } else {
                    let prefix = if visible { "" } else { "Курсор · " };
                    let top = self.filter.label(&self.atlas.world.column(a, b));
                    if top.is_empty() {
                        format!("{prefix}X {a}   Z {b}")
                    } else {
                        format!("{prefix}X {a}   Z {b}    ·    Y {top}")
                    }
                }
            };
            chip(
                &painter,
                m + vec2(14., 15.),
                &text,
                if hit.is_some() { MARK } else { MILK },
                std::iter::empty(),
            );
        }
        self.section(ui, profile, view);
        self.status(ui, footer, view, drawn);
        self.map_controls(ui, r);
    }
}
