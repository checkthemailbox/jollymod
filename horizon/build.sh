#!/bin/sh
# Builds the Horizon version: the Fabric version's assets and data, plus content/ (Horizon's own declarations).
set -e
cd "$(dirname "$0")"
# one version for both: the Fabric one in gradle.properties
V=$(sed -n 's/^version=//p' ../gradle.properties)
sed -i "s/^version = .*/version = \"$V\"/" horizon-mod.toml Cargo.toml
rm -rf assets data
cp -r ../src/main/resources/assets assets
cp -r ../src/main/resources/data data
cp -r content/. data/
cp -r content-assets/. assets/
# not generated: gen_content.py empties content-assets
cp -r hand-assets/. assets/
# what src/ embeds lies in assets/ too: the launcher copies only Rust files from src/
rm -rf assets/jollymod/jollymodels
cargo horizon-mod build "$@"
