#!/usr/bin/env bash
# takes.sh N DISPLAY : records the short film N times and compares every take with the first one, picture by picture.
set -u
n=$1 disp=$2; [ ! -e /etc/gametest-recording-display ] || disp=host; out=$PWD/build/filmcase
rm -rf "$out"; mkdir -p "$out"; T=$out/times.txt
mark() { echo "$(date +%s.%N | cut -c1-14) $*" >> "$T"; }
ln -sfn film-mmc ../MinecraftModConventions
ln -sfn film-bl ../BrainageLib
echo "host $(hostname) load $(cut -d' ' -f1-3 /proc/loadavg)" >> "$T"; mark start
(cd ../BrainageLib && ./gradlew --no-daemon --console=plain -q publishAllPublicationsToLocalRepository) > "$out/pub.log" 2>&1 || { tail -30 "$out/pub.log"; exit 90; }
(cd ../film-mmc && ./gradlew --no-daemon --console=plain -q publishAllPublicationsToLocalRepository) >> "$out/pub.log" 2>&1 || { tail -30 "$out/pub.log"; exit 91; }
mark published
G="./gradlew --no-daemon --console=plain -PuseLocalConventions=true -Pminecraftmodconventions_version=3.12.0"; [ "$disp" = host ] || G="$G -PrecordingDisplay=$disp"
export FILM_CASE=1 GTR_RECORDING_PROFILE=showcase GTR_RECORDING_FLIPBOOK=false GTR_RECORDING_TRACE=true
for i in $(seq "$n"); do
  rm -rf fabric/build/run build/run build/recordings
  mark "take$i start"
  $G :fabric:recordClientGameTest > "$out/record$i.log" 2>&1; rc=$?
  mark "take$i end rc=$rc"
  [ $rc = 0 ] || { tail -60 "$out/record$i.log"; exit $rc; }
  B=$(ls -t build/recordings/client-gametest-*.events.jsonl | head -1); B=${B%.events.jsonl}
  mkdir "$out/take$i"; cp "$B".json "$B".events.jsonl "$B".captions.bin "$B".mp4* "$B"-boundaries* "$out/take$i/"
  mv "$out/take$i/$(basename "$B").mp4" "$out/take$i/film.mp4"
  ffmpeg -v error -i "$out/take$i/film.mp4" -map 0:v -f framemd5 "$out/take$i/frames.md5"
  if [ "$i" -gt 1 ]; then
    ffmpeg -v error -i "$out/take1/film.mp4" -i "$out/take$i/film.mp4" -lavfi "[0:v][1:v]psnr=stats_file=$out/take$i/psnr.txt" -f null - 
    echo "take$i: $(paste <(grep -v '^#' "$out/take1/frames.md5" | awk '{print $NF}') <(grep -v '^#' "$out/take$i/frames.md5" | awk '{print $NF}') | awk '$1==$2{s++} END{print s+0, "of", NR, "pictures the same"}')" | tee -a "$T"
  fi
done
cat "$T"
