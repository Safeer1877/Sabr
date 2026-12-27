#!/usr/bin/env bash
# Fetches the Androids that the unit tests run on, before they need them. Robolectric asks one server once, and
# all tests fall when it is busy. Here a copy of it is asked first, and every file must be the one that is known.
set -uo pipefail
cd "$(dirname "$0")"
sums=$PWD/robolectric-files.sha512
place=${1:-$HOME/.m2/repository}/org/robolectric/android-all-instrumented
mkdir -p "$place" && cd "$place" || exit 1

fetch() {
  sum=$1 file=$2
  echo "$sum  $file" | sha512sum --check --status 2> /dev/null && return 0
  mkdir -p "$(dirname "$file")"
  for home in https://maven-central.storage-download.googleapis.com/maven2 https://repo.maven.apache.org/maven2; do
    curl -fsSL --retry 3 --retry-all-errors --retry-delay 5 --retry-max-time 60 --max-time 300 \
      -o "$file.part" "$home/org/robolectric/android-all-instrumented/$file" || continue
    if echo "$sum  $file.part" | sha512sum --check --status; then
      mv "$file.part" "$file"
      printf '%s' "$sum" > "$file.sha512"
      return 0
    fi
    echo "$file from $home is not the known one"
  done
  rm -f "$file.part"
  return 1
}

fetching=()
while read -r sum file; do
  fetch "$sum" "$file" &
  fetching+=("$!")
done < "$sums"
status=0
for one in "${fetching[@]}"; do wait "$one" || status=1; done
du -sh .
exit $status
