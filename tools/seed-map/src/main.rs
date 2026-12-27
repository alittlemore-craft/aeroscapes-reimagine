#![cfg_attr(target_os = "windows", windows_subsystem = "windows")]

mod map;
mod overlay;
mod seed;
use seed_map::survey;
use seed_map::{PACK_TARGET, PROFILE_VERSION, sites, terrain};
mod tiles;
mod viewer;
mod widgets;

use eframe::egui::{self, *};
use map::{Camera, Filter, HIGH, LIMIT, LOW};
use overlay::{Mode, Overlay};
use sites::SETS;
use survey::Survey;
use tiles::Atlas;
use widgets::*;

const FIRST: [i32; 2] = [-272, -296];

fn main() -> eframe::Result {
    let args: Vec<_> = std::env::args_os().skip(1).collect();
    let survey = match args.as_slice() {
        [] => None,
        [flag, dir] if flag == "--survey" => {
            Some(Survey::read(std::path::Path::new(dir)).unwrap_or_else(|e| {
                eprintln!("Не удалось открыть замер Java. {e}");
                std::process::exit(2);
            }))
        }
        _ => {
            eprintln!("seed-map [--survey DIRECTORY]");
            std::process::exit(2);
        }
    };
    let options = eframe::NativeOptions {
        viewport: ViewportBuilder::default()
            .with_inner_size([1280., 830.])
            .with_min_inner_size([846., 600.]),
        ..Default::default()
    };
    eframe::run_native(
        "seed-map  ·  Aeroscapes Reimagine",
        options,
        Box::new(|cc| {
            setup(&cc.egui_ctx);
            Ok(Box::new(App::new(cc.egui_ctx.clone(), survey)))
        }),
    )
}

#[derive(PartialEq, Eq, Clone, Copy)]
enum HeightMode {
    All,
    Window,
    Range,
}

struct App {
    input: String,
    seed: i64,
    camera: Camera,
    atlas: Atlas,
    cursor: [i32; 2],
    jump: [String; 2],
    error: bool,
    filter: Filter,
    mode: HeightMode,
    structures: bool,
    mode_sites: Mode,
    search: String,
    overlay: Overlay,
    survey: Option<Survey>,
    enabled: [bool; SETS.len()],
    biome: bool,
    slice: i32,
    scene: viewer::Scene,
}

impl App {
    fn new(ctx: Context, survey: Option<Survey>) -> Self {
        let seed = survey.as_ref().map_or(42, |s| s.seed);
        let mut enabled = [false; SETS.len()];
        enabled[0] = true;
        let mut mode_sites = Mode::Prediction;
        if survey.is_some() {
            enabled.fill(true);
            mode_sites = Mode::Survey;
        }
        Self {
            input: seed.to_string(),
            seed,
            camera: Camera::default(),
            overlay: Overlay::new(ctx.clone()),
            atlas: Atlas::new(seed, ctx),
            cursor: FIRST,
            jump: FIRST.map(|n| n.to_string()),
            error: false,
            filter: Filter::default(),
            mode: HeightMode::All,
            structures: survey.is_some(),
            survey,
            mode_sites,
            search: String::new(),
            enabled,
            biome: false,
            slice: 64,
            scene: viewer::Scene::default(),
        }
    }
    fn select(&mut self, pt: [i32; 2]) {
        self.cursor = pt.map(|n| n.clamp(-LIMIT, LIMIT));
        self.jump = self.cursor.map(|n| n.to_string());
        self.error = false;
    }
    fn set_seed(&mut self, n: i64) {
        if n != self.seed {
            self.seed = n;
            self.atlas.reset(n);
            self.overlay.clear();
            if self.mode_sites == Mode::Survey {
                self.mode_sites = Mode::Prediction;
                self.search.clear();
                self.enabled.fill(false);
                self.enabled[0] = true;
            }
            self.scene = viewer::Scene::default();
        }
        self.camera = Camera::default();
        self.select(FIRST);
    }
    fn header(&mut self, ctx: &Context) {
        TopBottomPanel::top("header")
            .frame(
                Frame::new()
                    .fill(Color32::WHITE)
                    .inner_margin(Margin::symmetric(20, 0)),
            )
            .exact_height(68.)
            .show(ctx, |ui| {
                ui.horizontal_centered(|ui| {
                    ui.spacing_mut().item_spacing.x = 12.;
                    let wide = ui.available_width() >= 1010.;
                    ui.allocate_ui_with_layout(
                        vec2(253., 52.),
                        Layout::top_down(Align::Min),
                        |ui| {
                            ui.set_min_width(253.);
                            ui.spacing_mut().item_spacing.y = 0.;
                            ui.label(bold("seed-map", 23.).color(TEAL));
                            let name = if wide { "Aeroscapes Reimagine" } else { "Верхний мир" };
                            caption(ui, format!("{name} · данные {PROFILE_VERSION}"));
                        },
                    );
                    ui.label(bold("Цель", 13.));
                    ui.spacing_mut().interact_size.y = 34.;
                    ComboBox::from_id_salt("pack")
                        .selected_text(PACK_TARGET)
                        .width(86.)
                        .show_ui(ui, |ui| {
                            ui.selectable_label(true, PACK_TARGET)
                                .on_hover_text("Версия сборки для этой карты");
                        })
                        .response
                        .on_hover_text(format!(
                            "Целевая сборка {PACK_TARGET}. Данные генерации получены на {PROFILE_VERSION}."
                        ));
                    ui.add_space(5.);
                    ui.label(bold("Сид", 13.));
                    let w =
                        (ui.available_width() - if wide { 335. } else { 125. }).clamp(158., 295.);
                    let entry = ui.add(
                        TextEdit::singleline(&mut self.input)
                            .hint_text("Число или текст")
                            .desired_width(w)
                            .margin(Margin::symmetric(10, 7)),
                    );
                    let n = seed::parse(&self.input);
                    let go = ui
                        .add_enabled(n.is_some(), primary("Открыть", 94.))
                        .clicked()
                        || submitted(ui, &entry);
                    if go && let Some(value) = n {
                        self.set_seed(value);
                    }
                    if wide {
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            ui.label(bold("Верхний мир", 14.).color(TEAL));
                            ui.label(RichText::new("Острова  /").size(14.).color(MUTED));
                        });
                    }
                });
            });
    }
    fn point_panel(&mut self, ui: &mut Ui) {
        heading(ui, "Координаты");
        ui.add_space(4.);
        let mut jump = false;
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 6.;
            for (axis, text) in ["X", "Z"].into_iter().zip(&mut self.jump) {
                ui.label(bold(axis, 13.).color(MUTED));
                let r = ui.add(
                    TextEdit::singleline(text)
                        .desired_width(67.)
                        .margin(Margin::symmetric(5, 6)),
                );
                jump |= submitted(ui, &r);
            }
            jump |= ui
                .add(Button::new(bold("Найти", 13.).color(TEAL)).min_size(vec2(55., 31.)))
                .clicked();
        });
        if jump {
            let parsed = self.jump.each_ref().map(|s| s.trim().parse::<i32>());
            if let [Ok(x), Ok(z)] = parsed
                && (-LIMIT..=LIMIT).contains(&x)
                && (-LIMIT..=LIMIT).contains(&z)
            {
                self.select([x, z]);
                self.camera.pan(x.into(), z.into());
            } else {
                self.error = true;
            }
        }
        if self.error {
            ui.colored_label(Color32::DARK_RED, "Введите целые X и Z в границах мира.");
        }
        let [x, z] = self.cursor;
        caption(ui, "Воздух над поверхностью · выбор яруса");
        let surfaces = self.atlas.world.column(x, z);
        if surfaces.is_empty() {
            ui.label(bold("Пустая колонка", 14.).color(MUTED));
        } else {
            ui.horizontal_wrapped(|ui| {
                for &s in surfaces.iter().rev() {
                    let color = map::surface_color(s);
                    let active = self.filter.contains(s)
                        && (!self.filter.overlap
                            || surfaces
                                .iter()
                                .filter(|&&t| self.filter.contains(t))
                                .count()
                                > 1);
                    let bg = if active {
                        map::mix(Color32::WHITE, color, 0.40)
                    } else {
                        PAPER
                    };
                    let label =
                        bold(format!("Y {}", s.y), 14.).color(if active { INK } else { MUTED });
                    if ui
                        .add(
                            Button::new(label)
                                .min_size(vec2(61., 29.))
                                .fill(bg)
                                .stroke(Stroke::new(1.0_f32, if active { color } else { RULE })),
                        )
                        .on_hover_text(format!(
                            "{} · показать ярус в 64 блока",
                            MATERIALS[s.material as usize - 1]
                        ))
                        .clicked()
                    {
                        self.mode = HeightMode::Window;
                        self.filter.window((s.y + 8).div_euclid(16) * 16 - 48);
                        self.filter.materials[s.material as usize - 1] = true;
                        self.filter.overlap = false;
                    }
                }
            });
        }
        if self.structures {
            for s in self.overlay.points.iter().filter(|m| m.x == x && m.z == z) {
                ui.label(bold(
                    format!("{}\n{}", self.mode_sites.label(), s.title()),
                    13.,
                ))
                .on_hover_text(s.start.map_or(SETS[s.set].id, |t| t.0));
            }
        }
    }
    fn band_panel(&mut self, ui: &mut Ui) {
        ui.horizontal(|ui| {
            heading(ui, "Высота полёта");
            right_text(ui, format!("{} … {}", self.filter.low, self.filter.high));
        });
        ui.add_space(4.);
        let f = &mut self.filter;
        ui.horizontal(|ui| {
            ui.spacing_mut().item_spacing.x = 4.;
            for (name, mode, w) in [
                ("Все", HeightMode::All, 52.),
                ("64 блока", HeightMode::Window, 88.),
                ("Диапазон", HeightMode::Range, 100.),
            ] {
                if segment(ui, name, self.mode == mode, w).clicked() {
                    if mode == HeightMode::All {
                        f.low = LOW;
                        f.high = HIGH;
                    }
                    if mode == HeightMode::Window {
                        f.window(if self.mode == HeightMode::All {
                            0
                        } else {
                            f.low
                        });
                    }
                    self.mode = mode;
                }
            }
        });
        if self.mode == HeightMode::Window {
            ui.horizontal(|ui| {
                if ui.button("−16").clicked() {
                    f.window(f.low - 16);
                }
                ui.spacing_mut().slider_width = 146.;
                let mut lo = f.low;
                if ui
                    .add(Slider::new(&mut lo, LOW..=HIGH - 63).show_value(false))
                    .changed()
                {
                    f.window(lo);
                }
                if ui.button("+16").clicked() {
                    f.window(f.low + 16);
                }
            });
        } else if self.mode == HeightMode::Range {
            ui.horizontal(|ui| {
                ui.label("От");
                ui.add(
                    DragValue::new(&mut f.low)
                        .range(LOW..=f.high)
                        .prefix("Y ")
                        .speed(1.),
                );
                ui.label("до");
                ui.add(
                    DragValue::new(&mut f.high)
                        .range(f.low..=HIGH)
                        .prefix("Y ")
                        .speed(1.),
                );
            });
        }
        range_bar(ui, f);
        ui.add_space(5.);
        for (i, label) in MATERIALS.iter().enumerate() {
            let swatch = [map::elevation(65), map::WATER, map::LAVA][i];
            ui.horizontal(|ui| {
                ui.checkbox(&mut f.materials[i], *label);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let (r, _) = ui.allocate_exact_size(vec2(17., 10.), Sense::hover());
                    ui.painter().rect_filled(r, 3, swatch);
                });
            });
        }
        ui.checkbox(&mut f.overlap, "Только наложения ярусов")
            .on_hover_text("Минимум две видимых поверхности в колонке");
    }
    fn experiment_panel(&mut self, ui: &mut Ui) {
        heading(ui, "Опытные слои");
        ui.add_space(3.);
        ui.checkbox(&mut self.biome, bold("Биомы · Верхний мир", 14.));
        if self.biome {
            ui.horizontal(|ui| {
                ui.label("Срез Y");
                ui.spacing_mut().slider_width = 128.;
                ui.add(Slider::new(&mut self.slice, LOW..=383));
            });
            let [x, z] = self.cursor;
            let id = self.atlas.world.biome(x, self.slice, z);
            caption(ui, format!("В выбранной точке · {}", map::biome_name(id)));
        }
        caption(
            ui,
            "Штриховка отмечает биомы на срезе. Наведите курсор для просмотра ID. На границах возможны расхождения.",
        );
        ui.add_space(4.);
        ui.checkbox(&mut self.structures, bold("Структуры", 14.));
        if !self.structures {
            caption(ui, "Показать прогноз построек или сетку возможных чанков.");
            return;
        }
        let survey = self.survey.as_ref().filter(|s| s.seed == self.seed);
        ui.horizontal(|ui| {
            let w = if survey.is_some() { 78. } else { 121. };
            for mode in [Mode::Prediction, Mode::Grid, Mode::Survey] {
                if mode == Mode::Survey && survey.is_none() {
                    continue;
                }
                if segment(ui, mode.label(), self.mode_sites == mode, w).clicked() {
                    self.mode_sites = mode;
                    self.search.clear();
                    if !self
                        .enabled
                        .iter()
                        .enumerate()
                        .any(|(i, on)| *on && mode.includes(i))
                    {
                        self.enabled[0] = true;
                    }
                }
            }
        });
        let count = (0..SETS.len())
            .filter(|&i| self.mode_sites.includes(i))
            .count();
        match self.mode_sites {
            Mode::Prediction => caption(
                ui,
                format!(
                    "Rust проверяет рельеф и биомы для {count} из {} наборов. Возможны ошибки.",
                    SETS.len()
                ),
            ),
            Mode::Grid => caption(
                ui,
                format!(
                    "Возможные чанки · {count} наборов. Наличие постройки и высота не проверены."
                ),
            ),
            Mode::Survey => {
                let r = survey.unwrap().radius * 16;
                caption(
                    ui,
                    format!(
                        "Замер Java · от −{r} до {} по X и Z. За границей данных нет.",
                        r - 1
                    ),
                );
            }
        }
        ui.add(
            TextEdit::singleline(&mut self.search)
                .hint_text("Поиск в списке по имени или ID")
                .desired_width(f32::INFINITY),
        );
        let search = self.search.trim().to_lowercase();
        let matches: Vec<_> = SETS
            .iter()
            .enumerate()
            .filter(|(i, s)| {
                self.mode_sites.includes(*i)
                    && (search.is_empty()
                        || s.name.to_lowercase().contains(&search)
                        || s.id.contains(&search)
                        || s.members.iter().any(|m| {
                            m.id.contains(&search)
                                || overlay::structure_name(m.id)
                                    .is_some_and(|n| n.to_lowercase().contains(&search))
                        }))
            })
            .collect();
        ui.horizontal(|ui| {
            for (label, value) in [("Выбрать все", true), ("Снять все", false)] {
                if ui.button(label).clicked() {
                    for &(i, _) in &matches {
                        self.enabled[i] = value;
                    }
                }
            }
        });
        if matches.is_empty() {
            caption(
                ui,
                "В списке нет совпадений. На карте видны отмеченные наборы.",
            )
        }
        let mut one = None;
        for (i, entry) in matches {
            ui.horizontal(|ui| {
                ui.allocate_ui_with_layout(vec2(182., 24.), Layout::top_down(Align::Min), |ui| {
                    ui.checkbox(&mut self.enabled[i], RichText::new(entry.name).size(13.))
                        .on_hover_text(entry.id);
                });
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    if ui
                        .add(Button::new(bold("Только", 13.)).min_size(vec2(60., 25.)))
                        .on_hover_text("Оставить на карте только этот набор")
                        .clicked()
                    {
                        one = Some(i)
                    }
                });
            });
        }
        if let Some(i) = one {
            self.enabled.fill(false);
            self.enabled[i] = true;
        }
    }
    fn sidebar(&mut self, ctx: &Context) {
        SidePanel::left("sidebar")
            .resizable(false)
            .exact_width(292.)
            .frame(Frame::new().fill(PAPER))
            .show(ctx, |ui| {
                ScrollArea::vertical()
                    .auto_shrink([false, false])
                    .show(ui, |ui| {
                        Frame::new()
                            .inner_margin(Margin::symmetric(20, 18))
                            .show(ui, |ui| {
                                ui.set_width(252.);
                                self.point_panel(ui);
                                divider(ui);
                                self.band_panel(ui);
                                divider(ui);
                                self.experiment_panel(ui);
                                divider(ui);
                                if ui
                                    .add_sized(
                                        [252., 32.],
                                        Button::new(bold("Сбросить фильтры", 13.).color(TEAL)),
                                    )
                                    .clicked()
                                {
                                    self.filter = Filter::default();
                                    self.mode = HeightMode::All;
                                    self.biome = false;
                                    self.structures = false;
                                    self.search.clear();
                                    self.mode_sites = Mode::Prediction;
                                    self.slice = 64;
                                    self.enabled.fill(false);
                                    self.enabled[0] = true;
                                }
                            });
                    });
            });
    }
}

impl eframe::App for App {
    fn update(&mut self, ctx: &Context, _frame: &mut eframe::Frame) {
        self.header(ctx);
        self.sidebar(ctx);
        egui::CentralPanel::default()
            .frame(Frame::new().fill(map::SEA))
            .show(ctx, |ui| {
                self.chart(ui);
            });
    }
}
