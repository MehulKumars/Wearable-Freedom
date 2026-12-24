#!/usr/bin/env bash
# Builds docs/demo.mp4 from the filmed screens in demo/film. Needs ffmpeg, about 12 GB of free disk, and
#   pip install skia-python uharfbuzz numpy scipy
# The clips come from DemoFilm.kt, which the "Film" workflow runs. All drawing is in film.py, all sound in sound.py.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
for clip in film/*.mp4; do [[ -f ${clip%.mp4}.raw ]] || ffmpeg -v error -y -i "$clip" -f rawvideo -pix_fmt bgra "${clip%.mp4}.raw"; done
python3 sound.py out/raw.wav
loud=$(ffmpeg -hide_banner -i out/raw.wav -af ebur128 -f null - 2>&1 | grep -E '^ +I:' | tail -n 1 | grep -oE '[-0-9.]+' | head -n 1)
ffmpeg -v error -y -i out/raw.wav -af "volume=$(python3 -c "print(-14.5-($loud))")dB,alimiter=limit=0.87:attack=4:release=60:level=disabled" -ar 48000 out/sound.wav
: > out/list.txt; part=0
for scene in "0 216" "216 288" "288 576" "576 936" "936 1080" "1080 1368" "1368 1656"; do
    part=$((part + 1)); python3 film.py render $scene "out/$part.mp4"; echo "file '$part.mp4'" >> out/list.txt
done
ffmpeg -v error -y -f concat -i out/list.txt -i out/sound.wav -map 0:v -map 1:a -c:v libx264 -preset medium -crf 21 \
    -pix_fmt yuv420p -color_primaries bt709 -color_trc bt709 -colorspace bt709 -g 60 -c:a aac -b:a 192k -movflags +faststart ../docs/demo.mp4
