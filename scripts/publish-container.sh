#!/bin/sh
# Build ghcr.io/rbe/erechnung from the shadow JAR already in build/libs.
# Pass --push to log in and push. Without --push the image is only built locally.
# A push tags MAJOR.MINOR.PATCH-RUN and latest. latest is the same image, not a
# second version. There is no sha tag and no v* tag.
set -eu
cd "$(dirname "$0")/.."
. ./scripts/valid-publish-version.sh

push=0
if [ "${1:-}" = "--push" ]; then
  push=1
elif [ -n "${1:-}" ]; then
  echo "publish-container: unknown argument: $1" >&2
  exit 2
fi

IMAGE="${IMAGE:-ghcr.io/rbe/erechnung}"
if ! publish_version=$(sh scripts/publish-version.sh); then
  if [ "$push" -eq 1 ]; then
    exit 1
  fi
  echo "publish-container: building a local image tag because the publish version was not resolved." >&2
  publish_version=local
fi
if [ "$push" -eq 1 ]; then
  if ! valid_publish_version "$publish_version"; then
    echo "publish-container: refusing to push $publish_version." >&2
    exit 1
  fi
  case $publish_version in
    v*)
      echo "publish-container: refusing to push a v* tag." >&2
      exit 1
      ;;
  esac
fi

logdir=build/job-logs
mkdir -p "$logdir"
: > "$logdir/publish-container.log"

note() {
  printf '%s\n' "$1" | tee -a "$logdir/publish-container.log"
}

podman_cmd() {
  if [ "${PODMAN_ROOTFUL:-}" = "1" ]; then
    sudo podman "$@"
  else
    podman "$@"
  fi
}

run_podman() {
  log=$1
  shift
  if [ "${PODMAN_ROOTFUL:-}" = "1" ]; then
    sh scripts/run-logged.sh "$log" sudo podman "$@"
  else
    sh scripts/run-logged.sh "$log" podman "$@"
  fi
}

command -v podman >/dev/null 2>&1 || {
  echo "publish-container: podman is required on PATH." >&2
  exit 1
}
if [ "${PODMAN_ROOTFUL:-}" = "1" ]; then
  command -v sudo >/dev/null 2>&1 || {
    echo "publish-container: sudo is required when PODMAN_ROOTFUL=1." >&2
    exit 1
  }
fi

jar=$(sh scripts/shadow-jar-path.sh)
runtime=$(sed -n 's/^FROM[[:space:]]*//p' Containerfile | head -n 1)
startup=$(sed -n 's/^exec java /java /p' scripts/container-entrypoint.sh | head -n 1 | sed 's/ "$@"$//')
revision=${GITHUB_SHA:-}
if [ -z "$revision" ]; then
  revision=$(git rev-parse HEAD 2>/dev/null || printf '%s' unknown)
fi

rm -rf build/container-context
mkdir -p build/container-context
cp "$jar" build/container-context/erechnung.jar
cp scripts/container-entrypoint.sh build/container-context/entrypoint.sh
cp .containerignore build/container-context/.containerignore

primary="$IMAGE:$publish_version"
note "building $primary from $jar on $runtime"
run_podman "$logdir/podman-version.txt" version
run_podman "$logdir/container-build.log" build \
  --pull \
  --file Containerfile \
  --build-arg "VERSION=$publish_version" \
  --build-arg "REVISION=$revision" \
  --tag "$primary" \
  build/container-context

image_id=$(podman_cmd image inspect --format '{{.Id}}' "$primary")
base_id=$(podman_cmd image inspect --format '{{.Id}}' "$runtime" 2>/dev/null || true)
taglist=$primary
digest=
smoke=not-run
push_state=not-run

write_image() {
  {
    printf 'runtime=%s\n' "$runtime"
    printf 'startup=%s\n' "$startup"
    printf 'native_slot=%s\n' "/opt/erechnung/erechnung"
    printf 'image=%s\n' "$IMAGE"
    printf 'version=%s\n' "$publish_version"
    printf 'tags=%s\n' "$taglist"
    printf 'id=%s\n' "$image_id"
    printf 'base_id=%s\n' "$base_id"
    printf 'digest=%s\n' "$digest"
    printf 'smoke=%s\n' "$smoke"
    printf 'push=%s\n' "$push_state"
  } > "$logdir/image.txt"
}

write_image
note "smoke $primary --help"
if run_podman "$logdir/container-smoke.log" run --rm "$primary" --help; then
  smoke=ok
else
  smoke=failed
  write_image
  note "smoke failed"
  exit 1
fi
write_image

if [ "$push" -ne 1 ]; then
  push_state=skipped
  write_image
  note "image built; push not requested"
  exit 0
fi

token=${GH_TOKEN:-${GITHUB_TOKEN:-}}
if [ -z "$token" ]; then
  push_state=failed
  write_image
  echo "publish-container: set GH_TOKEN or GITHUB_TOKEN with packages:write. The token is not printed." >&2
  exit 1
fi
user=${GITHUB_ACTOR:-${GH_ACTOR:-}}
if [ -z "$user" ]; then
  user=$(id -un)
fi

# latest moves onto the image just built. It is a second tag on that package version.
podman_cmd tag "$primary" "$IMAGE:latest"
taglist="$taglist $IMAGE:latest"
write_image

note "logging in to ghcr.io as $user"
if [ "${PODMAN_ROOTFUL:-}" = "1" ]; then
  printf '%s' "$token" | sudo podman login ghcr.io -u "$user" --password-stdin
else
  printf '%s' "$token" | podman login ghcr.io -u "$user" --password-stdin
fi

: > "$logdir/container-push.log"
for tag in $taglist; do
  note "pushing $tag"
  if ! run_podman "$logdir/container-push-one.log" push "$tag"; then
    cat "$logdir/container-push-one.log" >> "$logdir/container-push.log"
    push_state=failed
    write_image
    note "push failed for $tag"
    exit 1
  fi
  cat "$logdir/container-push-one.log" >> "$logdir/container-push.log"
done
digest=$(podman_cmd image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$primary" | head -n 1 || true)
push_state=ok
write_image
note "pushed $taglist"
