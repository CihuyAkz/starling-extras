//! Horizon's reviewed schema-1 catalog. It is deliberately separate from Sunrise's signed v2
//! index: the selected engine decides which registry the Android catalog reads.
use super::{
    FileRef, GAME, Kind, Project, Query, Source, SourceId, Support, Version,
    details::{Details, Image, Link, Tag, Tags},
    download,
};
use std::{
    fs,
    io::Read,
    path::{Path, PathBuf},
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};
use sunrise_mod_package::index::{self, Index};

pub const LOADER: &str = "horizon";

/// Horizon's published schema-1 registry.
pub const INDEX_URL: &str = "https://horizon-rust.github.io/horizon-mods/index.json";
/// Project pages are served from the Horizon site.
const SITE: &str = "https://playhorizon.dev/mods";
/// Refresh the index at most every ten minutes.
const FRESH: Duration = Duration::from_secs(600);
/// The last downloaded copy is kept independently from Sunrise's registry.
const CACHE: &str = "mod-browser/horizon-index.json";
/// Bound the index response even if the registry endpoint is compromised.
const MAX_INDEX: u64 = 16 << 20;

static LOADED: Mutex<Option<(Instant, Arc<Index>)>> = Mutex::new(None);

/// The active Horizon registry index, with an on-disk last-known-good fallback.
pub fn index() -> Result<Arc<Index>, String> {
    if let Some((at, index)) = LOADED.lock().unwrap().as_ref()
        && at.elapsed() < FRESH
    {
        return Ok(index.clone());
    }

    let cache = crate::ha_launcher::backend::game_home().join(CACHE);
    let current = match fetch_index() {
        Ok((index, text)) => {
            if let Some(parent) = cache.parent() {
                fs::create_dir_all(parent).map_err(|e| format!("{}: {e}", parent.display()))?;
            }
            let part = cache.with_extension("json.part");
            fs::write(&part, text).map_err(|e| format!("{}: {e}", part.display()))?;
            fs::rename(&part, &cache).map_err(|e| format!("{}: {e}", cache.display()))?;
            index
        }
        Err(error) => {
            let text = fs::read_to_string(&cache)
                .map_err(|_| format!("{error} No cached Horizon catalog is available."))?;
            Index::parse(&text).map_err(|cached| {
                format!("{error} The cached Horizon catalog is invalid: {cached}")
            })?
        }
    };
    let current = Arc::new(current);
    *LOADED.lock().unwrap() = Some((Instant::now(), current.clone()));
    Ok(current)
}

fn fetch_index() -> Result<(Index, String), String> {
    let response = download::agent(INDEX_URL)
        .get(INDEX_URL)
        .call()
        .map_err(|error| match error {
            ureq::Error::Status(code, _) => format!("Horizon's mod registry answered {code}."),
            ureq::Error::Transport(error) => {
                format!("Horizon's mod registry can't be reached: {error}")
            }
        })?;
    let mut text = String::new();
    response
        .into_reader()
        .take(MAX_INDEX)
        .read_to_string(&mut text)
        .map_err(|error| format!("Couldn't read Horizon's mod registry: {error}"))?;
    let index = Index::parse(&text)?;
    Ok((index, text))
}

fn kind_of(kind: &index::Kind) -> Option<Kind> {
    match kind {
        index::Kind::Mod | index::Kind::NativeMod => Some(Kind::Mod),
        index::Kind::ResourcePack => Some(Kind::ResourcePack),
        index::Kind::Shader | index::Kind::ShaderPack => Some(Kind::Shader),
        index::Kind::Modpack => Some(Kind::Modpack),
        index::Kind::DataPack => Some(Kind::DataPack),
        index::Kind::Other(_) => None,
    }
}

fn project_of(project: &index::Project) -> Option<Project> {
    let kind = kind_of(&project.kind)?;
    let mut game_versions = Vec::new();
    for version in &project.versions {
        if !game_versions.contains(&version.game) {
            game_versions.push(version.game.clone());
        }
    }
    let mut loaders = vec![LOADER.to_owned()];
    if cfg!(target_os = "android") && project.kind == index::Kind::NativeMod {
        loaders.push("hnmod".into());
    }
    Some(Project {
        source: SourceId::Horizon,
        id: project.id.clone(),
        slug: project.id.clone(),
        title: project.name.clone(),
        summary: project.summary.clone(),
        author: project.authors.join(", "),
        downloads: project.downloads,
        page: format!("{SITE}/{}", project.id),
        icon: project.icon.clone(),
        license: project.license.clone(),
        kind,
        game_versions,
        loaders,
    })
}

fn version_of(index: &Index, project: &index::Project, version: &index::Version) -> Version {
    let mut required: Vec<String> = version.requires.iter().map(|required| required.id.clone()).collect();
    if let Some(dependencies) = &version.dependencies {
        for dependency in dependencies.iter().filter(|dependency| !dependency.optional) {
            if !required.contains(&dependency.id) {
                required.push(dependency.id.clone());
            }
        }
    }
    Version {
        id: version.version.clone(),
        number: version.version.clone(),
        published: version.published.clone(),
        game_versions: vec![version.game.clone()],
        loaders: vec![LOADER.into()],
        files: vec![FileRef {
            url: version.file.url.clone(),
            name: version.file.name.clone(),
            size: version.file.size,
            sha512: None,
            sha256: Some(version.file.sha256.clone()),
            sha1: None,
            primary: true,
        }],
        required,
        blocked: index
            .revoked(&project.id, &version.file.sha256)
            .map(|revoked| format!("taken down: {}", revoked.reason)),
    }
}

fn matches(project: &index::Project, text: &str) -> bool {
    let hay = format!(
        "{} {} {} {} {} {}",
        project.id,
        project.name,
        project.summary,
        project.authors.join(" "),
        project.categories.join(" "),
        project.tags.join(" ")
    )
    .to_lowercase();
    text.split_whitespace()
        .all(|word| hay.contains(&word.to_lowercase()))
}

fn search(index: &Index, query: &Query) -> Vec<Project> {
    let mut found: Vec<Project> = index
        .projects
        .iter()
        .filter(|project| kind_of(&project.kind) == Some(query.kind))
        .filter(|project| matches(project, &query.text))
        .filter(|project| {
            query.everything || project.versions.iter().any(|version| version.game == GAME)
        })
        .filter_map(project_of)
        .collect();
    found.sort_by_key(|project| std::cmp::Reverse(project.downloads));
    found
        .into_iter()
        .skip(query.offset)
        .take(query.limit)
        .collect()
}

/// The Horizon registry source.
pub struct Registry;

impl Source for Registry {
    fn id(&self) -> SourceId {
        SourceId::Horizon
    }

    fn search(&self, query: &Query) -> Result<Vec<Project>, String> {
        let index = index()?;
        Ok(search(index.as_ref(), query))
    }

    fn project(&self, id: &str) -> Result<Project, String> {
        let index = index()?;
        let project = index
            .project(id)
            .ok_or_else(|| format!("{id} isn't in Horizon's registry."))?;
        project_of(project).ok_or_else(|| {
            format!(
                "{} is a {} in Horizon's registry: this launcher can't list that type yet.",
                project.name,
                project.kind.name()
            )
        })
    }

    fn versions(&self, project: &Project) -> Result<Vec<Version>, String> {
        let index = index()?;
        let found = index
            .project(&project.id)
            .ok_or_else(|| format!("{} isn't in Horizon's registry.", project.title))?;
        Ok(found
            .versions
            .iter()
            .map(|version| version_of(&index, found, version))
            .collect())
    }

    fn details(&self, project: &Project) -> Result<Details, String> {
        let index = index()?;
        let found = index
            .project(&project.id)
            .ok_or_else(|| format!("{} isn't in Horizon's registry.", project.title))?;
        let mut links = Vec::new();
        if found.source.starts_with("https://") {
            links.push(Link {
                label: "Source".into(),
                url: found.source.clone(),
            });
        }
        links.push(Link {
            label: "Horizon page".into(),
            url: project.page.clone(),
        });
        for owner in &found.owners {
            if valid_github_login(owner) {
                links.push(Link {
                    label: format!("@{owner}"),
                    url: format!("https://github.com/{owner}"),
                });
            }
        }
        let gallery = found
            .screenshots
            .iter()
            .filter(|url| url.starts_with("https://"))
            .map(|url| Image {
                url: url.clone(),
                title: String::new(),
                description: String::new(),
                featured: false,
            })
            .collect();
        Ok(Details {
            body: found.description.clone(),
            gallery,
            links,
            authors: found.authors.clone(),
            published: found
                .versions
                .last()
                .map(|version| version.published.clone())
                .unwrap_or_default(),
            updated: found
                .versions
                .first()
                .map(|version| version.published.clone())
                .unwrap_or_default(),
            categories: found
                .categories
                .iter()
                .map(|category| category.replace('-', " "))
                .collect(),
            ..Details::default()
        })
    }

    fn tags(&self, kind: Kind) -> Result<Tags, String> {
        let index = index()?;
        let mut categories = Vec::new();
        let mut tags = Vec::new();
        for project in index.projects.iter().filter(|project| kind_of(&project.kind) == Some(kind)) {
            for category in &project.categories {
                if !categories.iter().any(|tag: &Tag| tag.name == *category) {
                    categories.push(Tag {
                        name: category.clone(),
                        header: "Categories".into(),
                    });
                }
            }
            for tag in &project.tags {
                if !tags.iter().any(|found: &Tag| found.name == *tag) {
                    tags.push(Tag {
                        name: tag.clone(),
                        header: "Tags".into(),
                    });
                }
            }
        }
        categories.sort_by(|a, b| a.name.cmp(&b.name));
        tags.sort_by(|a, b| a.name.cmp(&b.name));
        categories.extend(tags);
        Ok(Tags {
            categories,
            ..Tags::default()
        })
    }
}

/// Horizon-specific compatibility; native source packages are not built by this Android APK.
pub fn support(kind: Kind, game_versions: &[String], loaders: &[String]) -> Support {
    if loaders.iter().any(|loader| loader == "hnmod") {
        return Support::No("Native Horizon source mods are not built by this Android launcher.".into());
    }
    let version_matches = game_versions.iter().any(|version| version == GAME);
    match kind {
        Kind::Mod if version_matches => Support::Works,
        Kind::Mod => Support::No("This Horizon mod is not published for this Minecraft version.".into()),
        Kind::ResourcePack | Kind::Shader if version_matches => Support::Works,
        Kind::ResourcePack | Kind::Shader => Support::Partial(
            "Made for another Minecraft version; compatibility may differ.".into(),
        ),
        Kind::Modpack => Support::No("Horizon modpacks are not imported by this Android catalog yet.".into()),
        Kind::DataPack => Support::Partial("Data pack compatibility depends on the target world.".into()),
    }
}

fn valid_github_login(login: &str) -> bool {
    (1..=39).contains(&login.len())
        && login
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-')
        && !login.starts_with('-')
        && !login.ends_with('-')
        && !login.contains("--")
}

#[allow(dead_code)]
fn _cache_path(home: &Path) -> PathBuf {
    home.join(CACHE)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn horizon_registry_uses_the_android_specific_catalog_source() {
        assert_eq!(Registry.id(), SourceId::Horizon);
        assert_eq!(INDEX_URL, "https://horizon-rust.github.io/horizon-mods/index.json");
        assert_eq!(LOADER, "horizon");
    }

    #[test]
    fn horizon_mods_and_assets_map_to_their_catalog_tabs() {
        assert_eq!(kind_of(&index::Kind::Mod), Some(Kind::Mod));
        assert_eq!(kind_of(&index::Kind::ResourcePack), Some(Kind::ResourcePack));
        assert_eq!(kind_of(&index::Kind::Shader), Some(Kind::Shader));
    }
}
