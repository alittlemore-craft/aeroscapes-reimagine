#!/usr/bin/env bash
# Only the survey classes and metadata enter the jar. Minecraft and NeoForge run on the server.
set -euo pipefail
if [[ $# != 1 && $# != 2 ]]; then
  echo "Usage from the pack root: bash $0 OUTPUT.jar [FOSSILS.bin]" >&2
  exit 2
fi
source_dir=$(cd "$(dirname "$0")" && pwd)
output=$1
classpath=$PWD/mods/aeroscapes-reimagine/build/moddev/artifacts/neoforge-21.1.248.jar
cache=$PWD/.cache/gradle/caches/modules-2/files-2.1

require_artifact() {
  if [[ ! -f "$1" ]]; then
    echo "Missing $1. Run make companion-check from the pack root first." >&2
    exit 1
  fi
}

add_module() {
  local dependency=("$cache/${1%/*}"/*/"${1##*/}.jar")
  require_artifact "${dependency[0]}"
  classpath+=":${dependency[0]}"
}

require_artifact "$classpath"
add_module net.neoforged/bus/8.0.5/bus-8.0.5
add_module net.neoforged/mergetool/2.0.3/mergetool-2.0.3-api
add_module net.neoforged.fancymodloader/loader/4.0.43/loader-4.0.43
add_module com.mojang/datafixerupper/8.0.16/datafixerupper-8.0.16
add_module com.mojang/brigadier/1.3.10/brigadier-1.3.10
add_module com.mojang/logging/1.2.7/logging-1.2.7
add_module com.google.code.gson/gson/2.10.1/gson-2.10.1
add_module org.slf4j/slf4j-api/2.0.9/slf4j-api-2.0.9

mkdir -p "$(dirname "$output")"
classes=$(mktemp -d "$(dirname "$output")/survey.XXXXXXXX")
trap 'rm -rf -- "$classes"' EXIT
javac -proc:none --release 21 -classpath "$classpath" -d "$classes" "$source_dir/StartSurvey.java" "$source_dir/Discoveries.java" "$source_dir/JigsawProfile.java"
mkdir -p "$classes/META-INF"
cp "$source_dir/neoforge.mods.toml" "$classes/META-INF/"
jar --create --file "$output" -C "$classes" .

if [[ $# == 2 ]]; then
  add_module io.github.alittlemorecraft/sky_fauna-neoforge-1.21.1/0.1.0.alpha.8/sky_fauna-neoforge-1.21.1-0.1.0.alpha.8
  add_module com.google.guava/guava/32.1.2-jre/guava-32.1.2-jre
  add_module com.mojang/authlib/6.0.54/authlib-6.0.54
  add_module it.unimi.dsi/fastutil/8.5.12/fastutil-8.5.12
  add_module org.joml/joml/1.10.5/joml-1.10.5
  add_module org.apache.commons/commons-lang3/3.14.0/commons-lang3-3.14.0
  javac -proc:none --release 21 -classpath "$classpath" -d "$classes" "$source_dir/Footprints.java"
  (cd "$classes" && java -classpath ".:$classpath" io.github.alittlemorecraft.sky_fauna.Footprints)
  cp "$classes/fossils.bin" "$2"
fi
