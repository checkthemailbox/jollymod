//! The skies of the dimensions: a picture all the way round, drawn behind everything (WorldSky of the Fabric version).
use crate::files::SKIES;
use mod_api::{ClientHost, ComputeCloudColorEvent, Identifier, PipelineBlend, RegisterRenderPipelinesEvent, RenderLevelStage, RenderLevelStageEvent, RenderPipeline, RenderPipelineRef, WorldDepth};
use std::sync::Mutex;

/// The pictures' size, also in sky.wgsl.
const PIXELS: usize = 1024 * 512;

struct Sky {
    pipeline: Option<RenderPipelineRef>,
    /// The picture the graphics card has.
    shown: &'static str,
}

static SKY: Mutex<Sky> = Mutex::new(Sky { pipeline: None, shown: "" });

fn id() -> Identifier {
    Identifier::parse("jollymod:sky").unwrap()
}

pub fn register(event: &mut RegisterRenderPipelinesEvent<'_>) {
    event.pipelines.push(RenderPipeline::new(id(), id(), PipelineBlend::Translucent, WorldDepth::Tested).reads_buffer("sky", PIXELS as u32 * 4).optional());
}

pub fn reload(host: &dyn ClientHost) {
    *SKY.lock().unwrap() = Sky { pipeline: host.render_assets().render_pipeline(&id()).ok(), shown: "" };
}

/// The name of the dimension of ours that the player is in.
fn here(host: &dyn ClientHost) -> Option<&'static str> {
    let id = host.local_player()?.entity().level(host)?.dimension().id(host)?;
    crate::worlds::DIMENSIONS.into_iter().find(|&d| id.strip_prefix("jollymod:") == Some(d))
}

pub fn draw(host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>) {
    if event.stage != RenderLevelStage::AfterSky {
        return;
    }
    let Some(&(name, picture)) = here(host).and_then(|d| SKIES.iter().find(|s| s.0 == d)) else { return };
    let mut sky = SKY.lock().unwrap();
    let Some(pipeline) = sky.pipeline else { return };
    if sky.shown != name {
        // three bytes fit a float exactly, whatever the graphics card does with its bits
        let data: Vec<u8> = picture.chunks_exact(3).flat_map(|c| ((c[0] as u32 | (c[1] as u32) << 8 | (c[2] as u32) << 16) as f32).to_le_bytes()).collect();
        if event.draw.write_pipeline_buffer(pipeline, 0, 0, &data).is_err() {
            return;
        }
        sky.shown = name;
    }
    let _ = event.draw.pipeline_screen(pipeline);
}

/// They have no clouds but those in the picture.
pub fn clouds(host: &dyn ClientHost, event: &mut ComputeCloudColorEvent<'_>) {
    if here(host).is_some() {
        event.color[3] = 0.0;
    }
}
