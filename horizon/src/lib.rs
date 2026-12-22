//! The Horizon version of the Jolly Mod. Its blocks, items, mobs and spawns are data files (gen_content.py writes them
//! from the Fabric version's own files); the code here is what data files cannot say.
use mod_api::*;
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};

mod adblock;
mod arms;
mod blood;
mod box_models;
mod boxes;
mod car;
mod car_client;
mod car_mesh;
mod animals;
mod christmas;
mod crater;
mod clock;
mod driver;
pub mod elytra;
pub mod fabric;
mod files;
mod gpu;
mod green_apple;
mod ground;
mod items;
mod jabba;
mod keys;
mod krampus;
mod little_things;
pub mod map_art;
mod math;
mod nuke;
mod mechanic;
mod mobs;
mod net;
mod phone;
mod pick;
mod portals;
mod pose;
mod relic;
mod relic_files;
mod relics;
mod render;
mod rig;
mod road_piece;
mod roads;
mod roadside;
mod screen_texture;
mod sky;
mod sync;
mod tpa;
mod traffic;
mod tv;
mod ui;
mod update;
mod view;
mod web;
mod worlds;
pub mod worn;

#[derive(Default)]
struct Mod {
    /// Ticks since the game started.
    time: AtomicU32,
    update: update::Check,
}

#[mod_api::horizon_mod]
impl Hooks for Mod {
    fn register(&self, r: &mut dyn Registrar, _cx: &RegistrationContext) {
        keys::register(r);
        tv::register(r);
        map_art::register(r);
        christmas::register(r);
        animals::register(r);
        nuke::register(r);
        worlds::register(r);
        road_piece::register(r);
        net::register(r);
        items::register(r);
        portals::register(r);
        relics::register(r);
        roadside::register(r);
        mechanic::register(r);
        mobs::register(r);
        jabba::register(r);
        phone::register(r);
        r.entity_part(car::ID, car::CarPart);
        r.entity_part(traffic::MOTORIST, traffic::Motorist);
        r.entity_part(krampus::ID, krampus::Krampus);
    }

    fn add_pack_finders(&self, _host: HostSide, event: &mut AddPackFindersEvent<'_>) {
        worlds::packs(event);
    }

    fn register_model_loaders(&self, _cx: &RegistrationContext, event: &mut RegisterModelLoadersEvent<'_>) {
        event.loaders.push(relic::LOADER.into());
        event.loaders.push(car_mesh::LOADER.into());
    }

    fn bake_model_loader(&self, _cx: &RegistrationContext, event: &mut BakeModelLoaderEvent<'_>) {
        if event.loader == relic::LOADER {
            relic::bake(event.model, event.quads);
        } else if event.loader == car_mesh::LOADER {
            car_mesh::bake(event.model, event.quads);
        }
    }

    fn standalone_models(&self, _cx: &RegistrationContext, event: &mut StandaloneModelsEvent<'_>) {
        event.models.extend(files::PARTS.iter().map(|part| format!("jollymod:parts/{part}")));
        event.models.extend(render::GPU.iter().chain(&blood::STAINS).map(|m| format!("jollymod:{m}")));
    }

    fn model_baking_completed(&self, host: &mut dyn ClientHost, _event: &mut ModelBakingCompletedEvent) {
        render::reload(host.render_assets());
        blood::reload(host.render_assets());
        sky::reload(host);
    }

    fn register_entity_renderers(&self, _cx: &RegistrationContext, event: &mut RegisterEntityRenderersEvent<'_>) {
        for (kind, renderer) in render::renderers() {
            event.renderers.register(kind, renderer);
        }
    }

    fn register_entity_layers(&self, _cx: &RegistrationContext, event: &mut mod_api::RegisterEntityLayersEvent<'_>) {
        worn::register(event);
    }

    fn register_entity_render_state_modifiers(&self, _cx: &RegistrationContext, event: &mut RegisterEntityRenderStateModifiersEvent<'_>) {
        let watch = render::watch();
        for (kind, _) in render::renderers() {
            event.modifiers.register(kind, watch.clone());
        }
        event.modifiers.register("minecraft:player".into(), watch);
    }

    fn register_special_model_renderer(&self, _cx: &RegistrationContext, event: &mut RegisterSpecialModelRendererEvent<'_>) {
        event.renderers.register("jollymod:car".into(), std::sync::Arc::new(render::CarItem));
        event.renderers.register_with_context("jollymod:gpu".into(), SpecialModelContext::FRAME, std::sync::Arc::new(render::GpuItem));
    }

    fn register_block_tint_sources(&self, _cx: &RegistrationContext, event: &mut RegisterBlockTintSourcesEvent<'_>) {
        relic::tints(event.sources);
        event.sources.register(vec![TintLayer::Vanilla(VanillaTint::Grass)], vec!["jollymod:grass_slope".into()]);
    }

    fn add_section_geometry(&self, _cx: &RegistrationContext, event: &mut AddSectionGeometryEvent<'_>) {
        event.renderers.register(std::sync::Arc::new(ground::Ground));
    }

    fn register_particle_providers(&self, _cx: &RegistrationContext, event: &mut RegisterParticleProvidersEvent<'_>) {
        event.providers.register("jollymod:blood".into(), std::sync::Arc::new(blood::Drop));
    }

    fn register_render_pipelines(&self, _cx: &RegistrationContext, event: &mut RegisterRenderPipelinesEvent<'_>) {
        sky::register(event);
    }

    fn render_level_stage(&self, host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>) {
        sky::draw(host, event);
        jabba::menu::outline(event);
        render::windows(host, event);
        car_client::draw(host, event);
        blood::draw(host, event);
    }

    fn compute_cloud_color(&self, host: &dyn ClientHost, event: &mut ComputeCloudColorEvent<'_>) {
        sky::clouds(host, event);
    }

    fn client_tick_post(&self, host: &mut dyn ClientHost, _event: &mut ClientTickPostEvent) {
        self.update.tick(host);
        jabba::menu::tick(host);
        phone::tick(host);
        phone::see_pockets(host);
        tv::watch::tick(host);
        green_apple::tick(host);
        map_art::client_tick(host);
        ui::tick(host);
        ground::prepare(host);
        render::make_skins(host);
        car_client::tick(host);
        blood::client_tick(host);
        driver::tick(host);
        render::tick(host);
        elytra::tick(host);
        worn::tick(host);
    }

    fn client_http_response(&self, host: &mut dyn ClientHost, event: &mut ClientHttpResponseEvent<'_>) {
        self.update.answer(host, event);
    }

    /// At the wheel the mouse wheel shifts the gears.
    fn mouse_scrolling(&self, host: &mut dyn ClientHost, event: &mut MouseScrollingEvent) -> Flow {
        let me = host.local_player().map(|p| p.entity());
        let car = view::car(host);
        if event.scroll[1] == 0.0 || car.and_then(|v| v.passengers(host)).is_none_or(|p| p.first().copied() != me) {
            return Flow::Continue;
        }
        let by = if event.scroll[1] > 0.0 { 1 } else { -1 };
        car_client::shifted(host, by);
        net::shift(host, by);
        Flow::Cancel
    }

    fn camera_pose(&self, host: &dyn ClientHost, event: &mut CameraPoseEvent<'_>) {
        view::follow(host, event);
        driver::camera(host, event);
        phone::look_through(event);
    }

    fn player_turn(&self, _host: &dyn ClientHost, event: &mut PlayerTurnEvent) -> Flow {
        view::turned(event);
        Flow::Continue
    }

    fn camera_roll(&self, _host: &dyn ClientHost, event: &mut CameraRollEvent) {
        event.roll += driver::roll();
    }

    fn living_model_posed(&self, _cx: &dyn LoopContext, event: &mut LivingModelPosedEvent<'_>) {
        driver::pose(event);
    }

    /// The driver's hands are at the wheel.
    fn render_hand(&self, host: &dyn ClientHost, event: &mut RenderHandEvent<'_, '_>) -> Flow {
        if driver::at_wheel() || phone::hides_hand() {
            return Flow::Cancel;
        }
        if phone::is_open() {
            arms::hold_phone(host, event);
            return Flow::Cancel;
        }
        Flow::Continue
    }

    fn player_input(&self, _host: &mut dyn ServerHost, event: &mut PlayerInputEvent<'_>) {
        car::hold_keys(event.player, event.flags);
    }

    fn interaction_key_mapping_triggered(&self, _host: &mut dyn ClientHost, event: &mut InteractionKeyMappingTriggeredEvent) -> Flow {
        jabba::menu::clicked(event)
    }

    fn screen_render_post(&self, host: &dyn ClientHost, event: &mut ScreenRenderPostEvent<'_>) {
        ui::with(host, |page| page.draw(host, event.draw, event.screen.mouse));
    }

    fn screen_render_background(&self, host: &dyn ClientHost, event: &mut ScreenRenderBackgroundEvent<'_>) {
        elytra::draw(host, event.draw, event.screen);
    }

    fn screen_mouse_button_pressed_pre(&self, host: &dyn ClientHost, event: &mut ScreenMouseButtonPressedPreEvent<'_>) -> Flow {
        if elytra::press(host, event.screen) == Flow::Cancel {
            return Flow::Cancel;
        }
        ui::with(host, |page| page.press(host, event.screen.mouse, event.button, event.modifiers))
    }

    fn screen_mouse_button_released_pre(&self, host: &dyn ClientHost, event: &mut ScreenMouseButtonReleasedPreEvent<'_>) -> Flow {
        ui::with(host, |page| page.release(host, event.screen.mouse, event.button))
    }

    fn screen_mouse_dragged_pre(&self, host: &dyn ClientHost, event: &mut ScreenMouseDraggedPreEvent<'_>) -> Flow {
        ui::with(host, |page| page.drag(host, event.screen.mouse, event.button))
    }

    fn screen_mouse_scrolled_pre(&self, host: &dyn ClientHost, event: &mut ScreenMouseScrolledPreEvent<'_>) -> Flow {
        ui::with(host, |page| page.scroll(host, event.screen.mouse, event.scroll[1] as f32))
    }

    fn screen_key_pressed_pre(&self, host: &dyn ClientHost, event: &mut ScreenKeyPressedPreEvent<'_>) -> Flow {
        ui::key(host, event.key, event.modifiers)
    }

    fn screen_key_released_pre(&self, host: &dyn ClientHost, event: &mut ScreenKeyReleasedPreEvent<'_>) -> Flow {
        ui::with(host, |page| page.key_up(host, event.key, event.modifiers))
    }

    fn render_frame_pre(&self, host: &mut dyn ClientHost, _event: &mut RenderFramePreEvent) {
        ui::frame(host);
        tv::watch::frame(host);
        map_art::frame(host);
        phone::frame_banner(host);
    }

    /// Nothing but the world is on a photo, and the bars at the bottom are not under the phone.
    fn render_gui_pre(&self, _host: &dyn ClientHost, _event: &mut RenderGuiPreEvent) -> Flow {
        if phone::photos::shooting() { Flow::Cancel } else { Flow::Continue }
    }

    fn gui_layer_pre(&self, _host: &dyn ClientHost, event: &mut GuiLayerPreEvent<'_>) -> Flow {
        if phone::covers(&event.layer.to_string()) { Flow::Cancel } else { Flow::Continue }
    }

    fn render_gui_post(&self, host: &dyn ClientHost, event: &mut RenderGuiPostEvent<'_>) {
        phone::hud(host, event);
        car_client::hud(event);
        little_things::price_tag(host, event);
    }

    fn anvil_update(&self, host: HostSide, event: &mut AnvilUpdateEvent<'_>) -> Flow {
        match host {
            HostSide::Server(host) => little_things::repair(&*host, event),
            HostSide::Client(host) => little_things::repair(&*host, event),
        }
        Flow::Continue
    }

    fn server_list_ping(&self, host: &mut dyn ServerHost, event: &mut ServerListPingEvent<'_>) -> Flow {
        little_things::ping(host, event);
        Flow::Continue
    }

    fn register_client_commands(&self, _host: &mut dyn ClientHost, event: &mut RegisterClientCommandsEvent<'_>) {
        map_art::commands(event.commands);
    }

    fn command(&self, host: &mut dyn ClientHost, event: &mut CommandEvent<'_>) -> Flow {
        if map_art::run(host, event.command) { Flow::Cancel } else { Flow::Continue }
    }

    fn screenshot(&self, host: &mut dyn ClientHost, event: &mut ScreenshotEvent<'_>) -> Flow {
        phone::photos::taken(host, event)
    }

    fn client_stopping(&self, _host: &mut dyn ClientHost, _event: &mut mod_api::ClientStoppingEvent) {
        web::stop();
    }

    fn client_chat(&self, _host: &mut dyn ClientHost, event: &mut ClientChatEvent<'_>) -> Flow {
        green_apple::said(event.original_message);
        Flow::Continue
    }

    fn client_player_logging_out(&self, host: &mut dyn ClientHost, _event: &mut ClientPlayerLoggingOutEvent) {
        tv::watch::left(host);
        map_art::client_left(host);
        phone::left();
    }

    fn menu_closed(&self, _host: &mut dyn ServerHost, event: &mut MenuClosedEvent) {
        jabba::closed(event.uuid);
    }

    fn screen_char_typed_pre(&self, host: &dyn ClientHost, event: &mut ScreenCharTypedPreEvent<'_>) -> Flow {
        ui::with(host, |page| page.typed(host, event.c))
    }

    fn screen_files_dropped(&self, host: &dyn ClientHost, event: &mut ScreenFilesDroppedEvent<'_>) {
        ui::with(host, |page| page.dropped(event.paths));
    }

    /// Right-clicking a car is for the car; with an empty hand none of the mod's peaceful mobs opens the empty shop of the
    /// wandering trader it copies.
    fn entity_interact(&self, mut host: HostSide, event: &mut EntityInteractEvent<'_>) -> Option<InteractionResult> {
        if event.kind == car::ID {
            if let HostSide::Server(host) = host {
                if let Some(player) = host.players().acting_player().filter(|_| event.hand == Hand::Main) {
                    car::clicked_by(player.uuid(), event.entity as u32);
                }
            }
            return Some(InteractionResult::Success);
        }
        if event.kind == jabba::ID {
            let leashed = |host: &dyn Host| host.entity(event.entity as u32).is_some_and(|e| jabba::leashed(host, e));
            return match host {
                HostSide::Server(host) if !leashed(host) && !jabba::leaves_alone(host, event.stack) => {
                    if let Some(player) = host.players().acting_player().filter(|_| event.hand == Hand::Main) {
                        jabba::ask(event.entity as u32, player.uuid(), jabba::Ask::Click);
                    }
                    Some(InteractionResult::Success)
                }
                HostSide::Client(host) if !leashed(host) && !jabba::leaves_alone(host, event.stack) => Some(InteractionResult::Success),
                _ => None,
            };
        }
        if event.kind == roadside::WORKER {
            return match host {
                HostSide::Server(host) => roadside::asked(host, event),
                _ => None,
            };
        }
        if let Some(done) = animals::clicked(&mut host, event) {
            return Some(done);
        }
        const SHOPS: [&str; 11] = [
            "motorist", "duck", "elf", "penguin", "reindeer", "christmas_hedgehog", "candy_cane_walrus", "snow_elk", "bone_hog", "lantern_deer", "glow_beetle",
        ];
        let name = event.kind.strip_prefix("jollymod:")?;
        (event.stack.is_none() && (SHOPS.contains(&name) || name == "cinder_ram")).then_some(InteractionResult::Consume)
    }

    fn break_block(&self, host: &mut dyn ServerHost, event: &mut BreakBlockEvent<'_>) -> Flow {
        relics::broken(host, event);
        Flow::Continue
    }

    fn attack_entity(&self, host: &mut dyn ServerHost, event: &mut AttackEntityEvent<'_>) -> Flow {
        if roadside::bought(host, event) { Flow::Cancel } else { Flow::Continue }
    }

    fn right_click_block(&self, mut host: HostSide, event: &mut RightClickBlockEvent<'_>) -> Flow {
        if tv::clicked(&mut host, event) || portals::clicked(host, event) { Flow::Cancel } else { Flow::Continue }
    }

    fn register_commands(&self, _host: &mut dyn ServerHost, event: &mut RegisterCommandsEvent<'_>) {
        tpa::commands(event.commands);
        tv::commands(event.commands);
        christmas::commands(event.commands);
        nuke::commands(event.commands);
        event.commands.push(Command::new("jabba"));
    }

    fn run_mod_command(&self, host: &mut dyn ServerHost, event: &mut RunModCommandEvent<'_>) -> Flow {
        let me = host.players().acting_player();
        if event.command.literals.first().is_some_and(|c| c == "jabba") {
            if let Some(me) = me {
                jabba::trips::whistle(host, me);
            }
            return Flow::Cancel;
        }
        if christmas::run(host, event.command, me) || nuke::run(host, event.command, me) || tv::run(event.command, me) || tpa::run(host, event.command, me) { Flow::Cancel } else { Flow::Continue }
    }

    fn hanging_break(&self, _host: &mut dyn ServerHost, event: &mut HangingBreakEvent<'_>) -> Flow {
        if event.player.is_none() && crater::holds_up(event.dimension, event.pos) { Flow::Cancel } else { Flow::Continue }
    }

    fn living_incoming_damage(&self, _level: &mut dyn LevelRandomHost, event: &mut LivingIncomingDamageEvent<'_>) -> Flow {
        let how = event.source.damage_type;
        if crater::spares(event.entity as u32, how) {
            return Flow::Cancel;
        }
        if [krampus::ID, christmas::SLEIGH, nuke::ID].contains(&event.kind) {
            return if how.ends_with("generic_kill") { Flow::Continue } else { Flow::Cancel };
        }
        if event.kind == car::ID {
            if how == "minecraft:player_attack" {
                car::punch(event.entity as u32, event.source.causing as u32, event.container.new_damage());
            }
            return if how.ends_with("generic_kill") { Flow::Continue } else { Flow::Cancel };
        }
        if let Some(flow) = jabba::hurt(event) {
            return flow;
        }
        // Krampus fights nobody: src/krampus.rs keeps him from having a target
        mobs::strikes(event)
    }

    fn living_damage_post(&self, _level: &mut dyn LevelRandomHost, event: &mut LivingDamagePostEvent<'_>) {
        blood::hurt(event);
    }

    fn living_death(&self, host: &mut dyn ServerHost, event: &mut LivingDeathEvent<'_>) -> Flow {
        jabba::died(host, event);
        car::died(host, event);
        phone::server::died(host, event);
        elytra::died(host, event);
        Flow::Continue
    }

    fn container_click(&self, host: &mut dyn ServerHost, event: &mut ContainerClickEvent<'_>) -> Flow {
        elytra::clicked(event, host)
    }

    fn living_drops(&self, host: &mut dyn ServerHost, event: &mut LivingDropsEvent<'_>) -> Flow {
        if event.kind == jabba::ID {
            jabba::drops(event, host);
        }
        animals::drops(event, host);
        Flow::Continue
    }

    fn player_logged_out(&self, host: &mut dyn ServerHost, event: &mut PlayerLoggedOutEvent<'_>) {
        jabba::orders::left(event.player);
        phone::server::left(host, event.player);
        elytra::left(event.player);
        tv::left(event.player);
        map_art::left(event.player);
    }

    fn server_stopping(&self, host: &mut dyn ServerHost, _event: &mut ServerStoppingEvent) {
        jabba::trips::stopping(host);
        mechanic::save(host);
    }

    fn server_stopped(&self, _host: &mut dyn ServerHost, _event: &mut ServerStoppedEvent) {
        jabba::stopped();
        phone::server::stopped();
        roadside::stopped();
        tv::stopped();
        map_art::stopped();
        christmas::stopped();
        nuke::stopped();
        crater::stopped();
        mechanic::stopped();
    }

    fn level_tick_post(&self, host: HostSide, event: &mut LevelTickPostEvent) {
        if let HostSide::Server(host) = host {
            items::tick(host, event.level);
            portals::level_tick(host, event.level);
            relics::tick(host, event.level);
            phone::server::level_tick(host, event.level);
            elytra::level_tick(host, event.level);
            tv::level_tick(host, event.level);
            map_art::level_tick(host, event.level);
            christmas::level_tick(host, event.level, self.time.load(Relaxed));
            animals::level_tick(host, event.level, self.time.load(Relaxed));
            nuke::level_tick(host, event.level);
            crater::level_tick(host, event.level);
            little_things::level_tick(host, event.level, self.time.load(Relaxed));
            jabba::trips::level_tick(host, event.level, self.time.load(Relaxed));
        }
    }

    fn server_tick(&self, host: &mut dyn ServerHost, event: &mut ServerTickEvent<'_>) {
        if !matches!(event.phase, ServerTickPhase::ServerTickEnd { world_running: true, .. }) {
            return;
        }
        jabba::tick(host, self.time.fetch_add(1, Relaxed) + 1);
        car::tick(host);
        mobs::tick(host);
        blood::tick(host);
        traffic::tick(host);
        krampus::tick(host);
        portals::tick(host);
        tpa::tick(host);
        map_art::tick(host);
        christmas::tick(host, self.time.load(Relaxed));
        little_things::nobody_hides(host, self.time.load(Relaxed));
        if self.time.load(Relaxed) % 200 == 0 {
            mechanic::save(host);
        }
        phone::server::tick(host);
    }
}
