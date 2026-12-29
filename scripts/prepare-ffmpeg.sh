#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
media="$root/.build-deps/media"
decoder="$media/libraries/decoder_ffmpeg/src/main"
ffmpeg="$decoder/jni/ffmpeg"
ndk="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK 26.1.10909125}"

if [[ ! -d "$media/.git" ]]; then
    mkdir -p "$root/.build-deps"
    git clone --quiet --filter=blob:none --sparse --depth=1 --branch 1.5.1 \
        https://github.com/androidx/media.git "$media"
    git -C "$media" sparse-checkout set libraries/decoder_ffmpeg
fi
if [[ "$(git -C "$media" rev-parse HEAD)" != "76088cd6af7f263aba238b7a48d64bd4f060cb8b" ]]; then
    echo "Unexpected Media3 source revision in $media" >&2
    exit 1
fi

if [[ ! -d "$ffmpeg/.git" ]]; then
    git clone --quiet --depth=1 --branch n6.0.1 https://github.com/FFmpeg/FFmpeg.git "$ffmpeg"
fi
if [[ "$(git -C "$ffmpeg" rev-parse HEAD)" != "c41ff724ede7da657762d61097e26fac296c53bf" ]]; then
    echo "Unexpected FFmpeg source revision in $ffmpeg" >&2
    exit 1
fi

bash "$decoder/jni/build_ffmpeg.sh" "$decoder" "$ndk" linux-x86_64 26 alac
