use crate::map::{Filter, HIGH, LOW, elevation};
use eframe::egui::*;

pub const PAPER: Color32 = Color32::from_rgb(247, 249, 247);
pub const INK: Color32 = Color32::from_rgb(23, 54, 58);
pub const TEAL: Color32 = Color32::from_rgb(13, 110, 99);
pub const MUTED: Color32 = Color32::from_rgb(81, 107, 114);
pub const RULE: Color32 = Color32::from_rgb(209, 222, 219);
pub const MATERIALS: [&str; 3] = ["Порода", "Вода", "Лава"];

pub fn title(size: f32) -> FontId {
    FontId::new(size, FontFamily::Name("semibold".into()))
}
pub fn bold(s: impl Into<String>, size: f32) -> RichText {
    RichText::new(s).font(title(size)).color(INK)
}
pub fn setup(ctx: &Context) {
    let mut fonts = FontDefinitions::default();
    fonts.font_data.insert(
        "open".into(),
        FontData::from_static(include_bytes!("../fonts/OpenSans-Regular.ttf")).into(),
    );
    fonts.font_data.insert(
        "semibold".into(),
        FontData::from_static(include_bytes!("../fonts/OpenSans-SemiBold.ttf")).into(),
    );
    let family = fonts.families.get_mut(&FontFamily::Proportional).unwrap();
    family.insert(0, "open".into());
    let mut strong = family.clone();
    strong.insert(0, "semibold".into());
    fonts
        .families
        .insert(FontFamily::Name("semibold".into()), strong);
    ctx.set_fonts(fonts);
    ctx.set_visuals(Visuals::light());
    ctx.style_mut(|s| {
        s.spacing.item_spacing = vec2(8., 6.);
        s.spacing.button_padding = vec2(9., 5.);
        s.spacing.interact_size.y = 22.;
        s.spacing.icon_width = 17.;
        s.spacing.scroll.floating_width = 5.;
        s.spacing.scroll.dormant_handle_opacity = 0.65;
        s.spacing.scroll.active_handle_opacity = 0.75;
        s.text_styles
            .insert(TextStyle::Body, FontId::proportional(14.));
        s.text_styles
            .insert(TextStyle::Button, FontId::proportional(14.));
        let v = &mut s.visuals;
        v.override_text_color = Some(INK);
        v.hyperlink_color = TEAL;
        v.selection.bg_fill = TEAL;
        v.selection.stroke = Stroke::new(1.0_f32, Color32::WHITE);
        v.panel_fill = PAPER;
        v.extreme_bg_color = Color32::WHITE;
        v.widgets.noninteractive.bg_stroke = Stroke::new(1.0_f32, RULE);
        for w in [
            &mut v.widgets.inactive,
            &mut v.widgets.hovered,
            &mut v.widgets.active,
            &mut v.widgets.open,
        ] {
            w.corner_radius = CornerRadius::same(6);
            w.bg_stroke = Stroke::new(1.0_f32, RULE);
            w.weak_bg_fill = Color32::from_rgb(231, 239, 236);
            w.fg_stroke = Stroke::new(1.8_f32, TEAL);
        }
        v.widgets.hovered.bg_stroke = Stroke::new(1.0_f32, TEAL);
        v.widgets.hovered.weak_bg_fill = Color32::from_rgb(214, 235, 227);
    });
}

pub fn heading(ui: &mut Ui, label: &str) {
    ui.label(bold(label, 16.));
}
pub fn caption(ui: &mut Ui, label: impl Into<String>) {
    ui.label(RichText::new(label).size(12.).color(MUTED));
}
pub fn right_text(ui: &mut Ui, text: String) {
    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
        ui.label(bold(text, 12.).color(TEAL));
    });
}
pub fn primary(label: &str, w: f32) -> Button<'static> {
    Button::new(bold(label, 14.).color(Color32::WHITE))
        .min_size(vec2(w, 34.))
        .fill(TEAL)
        .stroke(Stroke::NONE)
}
pub fn submitted(ui: &Ui, r: &Response) -> bool {
    r.lost_focus() && ui.input(|i| i.key_pressed(Key::Enter))
}
pub fn segment(ui: &mut Ui, name: &str, active: bool, w: f32) -> Response {
    let mut b = Button::new(bold(name, 13.).color(if active { Color32::WHITE } else { INK }))
        .min_size(vec2(w, 32.));
    if active {
        b = b.fill(TEAL).stroke(Stroke::NONE);
    }
    ui.add(b)
}
pub fn divider(ui: &mut Ui) {
    ui.add_space(7.);
    ui.separator();
    ui.add_space(7.);
}
pub fn range_bar(ui: &mut Ui, f: &Filter) {
    let (r, _) = ui.allocate_exact_size(vec2(252., 13.), Sense::hover());
    let p = ui.painter();
    for i in 0..126 {
        let x = r.left() + i as f32 * 2.;
        let y = LOW + i * (HIGH - LOW) / 126;
        let c = if (f.low..=f.high).contains(&y) {
            elevation(y)
        } else {
            RULE
        };
        p.rect_filled(
            Rect::from_min_size(pos2(x, r.top() + 4.), vec2(2., 6.)),
            0,
            c,
        );
    }
    for y in [f.low, f.high] {
        let x = r.left() + r.width() * (y - LOW) as f32 / (HIGH - LOW) as f32;
        p.line_segment(
            [pos2(x, r.top() + 1.), pos2(x, r.bottom())],
            Stroke::new(2.0_f32, INK),
        );
    }
}
