#!/bin/bash
# Morphe build + patch tooling for Claude cloud environments (needs open network access).
# Installs to /opt/morphe: Android SDK, Morphe libraries built from public source
# (GitHub Packages needs a token these sessions don't have), and the morphe-desktop CLI.
# Commands added: morphe-build [repo dir], morphe-cli <args>.
# Keep the versions below in step with flyboy-patches' gradle/libs.versions.toml and settings.gradle.kts.
set -euo pipefail
PLUGIN=2.3.1 PATCHER=2.9.0 LIBRARY=2.5.0-dev.2 QUACKJS=0.2.0
DESKTOP=2.8.0 DESKTOP_PATCHER=2.9.1
CMDTOOLS=17093898

ROOT=/opt/morphe
export ANDROID_HOME=$ROOT/android-sdk
# The builds only need these to be non-empty; nothing is fetched with them.
export GITHUB_ACTOR="${GITHUB_ACTOR:-anonymous}" GITHUB_TOKEN="${GITHUB_TOKEN:-none}"
mkdir -p $ROOT/src $ROOT/bin

if [ ! -x $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager ]; then
  tmp=$(mktemp -d)
  curl -fsSL --retry 4 -o $tmp/t.zip https://dl.google.com/android/repository/commandlinetools-linux-${CMDTOOLS}_latest.zip
  unzip -q $tmp/t.zip -d $tmp
  mkdir -p $ANDROID_HOME/cmdline-tools && mv $tmp/cmdline-tools $ANDROID_HOME/cmdline-tools/latest
  rm -rf $tmp
fi
SDKM=$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager
yes | $SDKM --licenses >/dev/null 2>&1 || true
$SDKM "platforms;android-36" "build-tools;36.0.0" "platform-tools" >/dev/null

# Publishing to the local Maven repo doesn't need the upstream GPG signature.
cat > $ROOT/nosign.gradle <<'G'
gradle.taskGraph.whenReady { graph -> graph.allTasks.findAll { it instanceof org.gradle.plugins.signing.Sign }.each { it.enabled = false } }
G

# Maven Central sometimes answers 429. Downloads already made stay cached, so retrying gets further each time.
retry() { local i; for i in 1 2 3 4 5; do "$@" && return 0; [ $i = 5 ] || sleep $((i * 30)); done; return 1; }
# Use Google's mirror of Maven Central for every Gradle build on this machine (Central rate-limits shared cloud IPs).
mkdir -p "$HOME/.gradle/init.d"
cat > "$HOME/.gradle/init.d/central-mirror.gradle" <<'G'
def mirror = { repo ->
    if (repo instanceof MavenArtifactRepository && repo.url.host in ['repo.maven.apache.org', 'repo1.maven.org']) {
        repo.url = 'https://maven-central.storage-download.googleapis.com/maven2/'
    }
}
beforeSettings { s ->
    s.pluginManagement.repositories.configureEach(mirror)
    s.dependencyResolutionManagement.repositories.configureEach(mirror)
}
allprojects {
    buildscript.repositories.configureEach(mirror)
    repositories.configureEach(mirror)
}
G
clone() { [ -d "$3" ] || git clone -q -c advice.detachedHead=false --depth 1 --branch "$2" https://github.com/MorpheApp/$1 "$3"; }
publish() { (cd "$1" && ./gradlew publishToMavenLocal --no-daemon -q -I $ROOT/nosign.gradle); }

clone morphe-patches-gradle-plugin v$PLUGIN $ROOT/src/plugin
clone morphe-patcher v$PATCHER $ROOT/src/patcher
clone morphe-patcher v$DESKTOP_PATCHER $ROOT/src/patcher-desktop
clone morphe-patches-library v$LIBRARY $ROOT/src/library
clone quackjs-java v$QUACKJS $ROOT/src/quackjs
clone morphe-desktop v$DESKTOP $ROOT/src/desktop
# A setup script is only cached if it finishes in about 5 minutes, so independent builds run side by side.
step() { local start=$SECONDS; retry publish $ROOT/src/$1; echo "== $1 done in $((SECONDS - start))s (at ${SECONDS}s)"; }
# ProGuard shrinking and release signing are skipped: they are slow and only matter for distribution.
build_desktop() { (cd $ROOT/src/desktop && ./gradlew shadowJar -x minifyShadowJar -x signShadowJar --no-daemon -q); }

( step patcher-desktop && retry build_desktop && echo "== desktop done at ${SECONDS}s" ) & A=$!
( step quackjs ) & B=$!
( step plugin && step patcher && step library ) & C=$!
for job in $A $B $C; do wait $job; done
cp "$(ls -S $ROOT/src/desktop/build/libs/*-all.jar | head -1)" $ROOT/morphe-desktop.jar

cat > /usr/local/bin/morphe-cli <<'W'
#!/bin/sh
exec java -jar /opt/morphe/morphe-desktop.jar "$@"
W
cat > /usr/local/bin/morphe-build <<'W'
#!/bin/sh
# Usage: morphe-build [patches repo dir]. Output: <repo>/patches/build/libs/*.mpp
export ANDROID_HOME=/opt/morphe/android-sdk
export GITHUB_ACTOR="${GITHUB_ACTOR:-anonymous}" GITHUB_TOKEN="${GITHUB_TOKEN:-none}"
cd "${1:-.}" && exec ./gradlew :patches:buildAndroid --no-daemon
W
chmod +x /usr/local/bin/morphe-cli /usr/local/bin/morphe-build
echo "Morphe tooling ready."
