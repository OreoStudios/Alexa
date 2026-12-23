#!/usr/bin/env bash
# Builds data/knowledge.jsonl.gz from an OEssentials checkout. Run it for every OEssentials release.
# Usage: scripts/index.sh <OEssentials checkout>
set -euo pipefail
checkout=$(cd "$1" && { pwd -W 2>/dev/null || pwd; })
resources="$checkout/src/main/resources"
# Only what server owners can already read: the docs folder, the config defaults, plugin.yml and the English language file.
published=("$checkout/docs" "$resources/config" "$resources/plugin.yml" "$resources/config.yml" "$resources/settings.yml"
  "$resources/config/lang/lang_en.yml")
cd "$(dirname "$0")/.."
export ALEXA_INDEX_PUBLISHED=$(IFS=,; echo "${published[*]}")
export ALEXA_INDEX_SOURCE="$checkout/src/main/java"
export ALEXA_INDEX_VERSION=$(sed -n 's/^version=\(.*\)$/\1/p' "$checkout/gradle.properties" | head -1)
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar target/alexa-0.1.0-SNAPSHOT.jar --spring.profiles.active=index
