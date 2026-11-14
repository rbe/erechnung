#!/usr/bin/env python3
"""Delete published image versions and GitHub releases older than the one we keep.

The current item is the version just published (MAJOR.MINOR.PATCH-RUN). The
former is the newest item strictly older than that. Every item older than the
former is deleted. The current item and the former stay. An item newer than
the current publish stays. When the publish is the newest item, that is the
current item and one former.

`latest` is a tag on the current image version, not another version. A run
that finds only the current item deletes nothing. A missing current item
deletes nothing and fails.
"""

import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path
from urllib.parse import quote

PUBLISH_VERSION_RE = re.compile(
    r"^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)-([1-9][0-9]*)$"
)


def main(argv):
    if len(argv) != 1 or argv[0] not in {"plan", "container", "releases"}:
        sys.stderr.write("usage: cleanup-published.py plan|container|releases\n")
        return 2
    if argv[0] == "plan":
        return plan_command()
    if argv[0] == "container":
        return container_main()
    return releases_main()


def plan_command():
    try:
        payload = json.load(sys.stdin)
        if not isinstance(payload, dict) or not isinstance(payload.get("items"), list):
            raise ValueError("plan input must be an object with an items list")
        result = retention(payload["items"], payload["current"])
    except KeyError:
        sys.stderr.write("cleanup: current item is not in the list; deleting nothing\n")
        write_plan({"current": None, "former": None, "delete": []})
        return 1
    except ValueError as error:
        sys.stderr.write(f"cleanup: {error}; deleting nothing\n")
        write_plan({"current": None, "former": None, "delete": []})
        return 1
    write_plan(result)
    return 0


def write_plan(result):
    json.dump(result, sys.stdout, sort_keys=True)
    sys.stdout.write("\n")


def retention(items, current_id):
    by_id = {}
    parsed = []
    for item in items:
        if "id" not in item or "created_at" not in item:
            raise ValueError("each item needs an id and created_at")
        item_id = item["id"]
        if item_id in by_id:
            raise ValueError(f"duplicate id {item_id}")
        copied = {"id": item_id, "created_at": parse_time(item["created_at"])}
        by_id[item_id] = copied
        parsed.append(copied)
    if current_id not in by_id:
        raise KeyError(current_id)
    current_when = by_id[current_id]["created_at"]
    older = [
        item
        for item in parsed
        if item["id"] != current_id and item["created_at"] < current_when
    ]
    former_id = None
    if older:
        former = max(older, key=lambda item: (item["created_at"], str(item["id"])))
        former_id = former["id"]
    delete = [item["id"] for item in older if item["id"] != former_id]
    delete.sort(key=lambda item_id: (by_id[item_id]["created_at"], str(item_id)))
    if current_id in delete or former_id in delete:
        raise ValueError("refusing to delete a kept id")
    return {"current": current_id, "former": former_id, "delete": delete}


def parse_time(value):
    if not isinstance(value, str) or not value.strip():
        raise ValueError("missing timestamp")
    text = value.strip().replace("Z", "+00:00")
    try:
        parsed = datetime.fromisoformat(text)
    except ValueError as error:
        raise ValueError(f"bad timestamp {value}") from error
    if parsed.tzinfo is None:
        raise ValueError(f"timestamp needs a timezone: {value}")
    return parsed


def container_main():
    if require_token() is None:
        return 1
    version = current_publish_version()
    if version is None:
        return 1
    image = os.environ.get("IMAGE") or "ghcr.io/rbe/erechnung"
    try:
        path = container_versions_path(image)
        items = load_with_retry(
            lambda: container_items(fetch_pages(path)),
            lambda found: current_image_ready(found, version),
        )
    except (ValueError, KeyError) as error:
        sys.stderr.write(f"cleanup: {error}; deleting nothing\n")
        return 1
    matches = [item for item in items if version in item["tags"]]
    if len(matches) != 1:
        sys.stderr.write(
            f"cleanup: expected one image version tagged {version}; found {len(matches)}; deleting nothing\n"
        )
        return 1
    current = matches[0]
    if "latest" not in current["tags"]:
        sys.stderr.write("cleanup: current image version is not tagged latest; deleting nothing\n")
        return 1
    try:
        plan = retention(items, current["id"])
    except KeyError:
        sys.stderr.write("cleanup: current image version is not in the list; deleting nothing\n")
        return 1
    except ValueError as error:
        sys.stderr.write(f"cleanup: {error}; deleting nothing\n")
        return 1
    by_id = {item["id"]: item for item in items}
    for item_id in plan["delete"]:
        tags = by_id[item_id]["tags"]
        if version in tags or "latest" in tags:
            sys.stderr.write("cleanup: refusing to delete the published image version; deleting nothing\n")
            return 1

    def delete_one(item_id):
        run_gh(["api", "--method", "DELETE", f"{path}/{item_id}"])

    return finish(plan, delete_one, "image version")


def releases_main():
    if require_token() is None:
        return 1
    version = current_publish_version()
    if version is None:
        return 1
    try:
        items = load_with_retry(
            lambda: release_items(fetch_pages(releases_path())),
            lambda found: any(item["id"] == version for item in found),
        )
    except (ValueError, KeyError) as error:
        sys.stderr.write(f"cleanup: {error}; deleting nothing\n")
        return 1
    if not any(item["id"] == version for item in items):
        sys.stderr.write(f"cleanup: release {version} is not published; deleting nothing\n")
        return 1
    try:
        plan = retention(items, version)
    except KeyError:
        sys.stderr.write("cleanup: current release is not in the list; deleting nothing\n")
        return 1
    except ValueError as error:
        sys.stderr.write(f"cleanup: {error}; deleting nothing\n")
        return 1
    if version in plan["delete"]:
        sys.stderr.write("cleanup: refusing to delete the current release; deleting nothing\n")
        return 1

    def delete_one(tag):
        run_gh(release_delete_args(tag, version))

    return finish(plan, delete_one, "release")


def finish(plan, delete_one, noun):
    print(f"cleanup: current {noun} {plan['current']}")
    if plan["former"] is None:
        print(f"cleanup: no former {noun}; deleting nothing")
        return 0
    if not plan["delete"]:
        print(f"cleanup: keeping the current {noun} and one former; deleting nothing")
        return 0
    print(f"cleanup: former {noun} {plan['former']}")
    for item_id in plan["delete"]:
        if item_id == plan["current"] or item_id == plan["former"]:
            sys.stderr.write(f"cleanup: refusing to delete a kept {noun}; stopping\n")
            return 1
        print(f"cleanup: deleting {noun} {item_id}")
        delete_one(item_id)
    return 0


def release_delete_args(tag, current):
    if str(tag) == str(current):
        raise ValueError("refusing to delete the current release")
    command = ["release", "delete", str(tag), "--yes"]
    # Only the publish name MAJOR.MINOR.PATCH-RUN owns a git tag we created for
    # that release. A v* tag is the version source and stays in git.
    if PUBLISH_VERSION_RE.fullmatch(str(tag)):
        command.append("--cleanup-tag")
    return command


def container_versions_path(image):
    parts = image.split("/")
    if len(parts) < 3 or parts[0] != "ghcr.io" or not parts[1] or not "".join(parts[2:]):
        raise ValueError("IMAGE must be ghcr.io/<owner>/<name>")
    owner = parts[1]
    package = quote("/".join(parts[2:]).lower(), safe="")
    user = json.loads(run_gh(["api", f"users/{owner}"]))
    kind = user.get("type")
    if kind == "Organization":
        root = "orgs"
    elif kind == "User":
        root = "users"
    else:
        raise ValueError(f"unsupported owner type for {owner}")
    return f"/{root}/{owner}/packages/container/{package}/versions"


def releases_path():
    repo = os.environ.get("GITHUB_REPOSITORY", "")
    owner, separator, name = repo.partition("/")
    if separator != "/" or not owner or not name or "/" in name:
        raise ValueError("GITHUB_REPOSITORY must be owner/name")
    return f"/repos/{owner}/{name}/releases"


def current_image_ready(items, version):
    matches = [item for item in items if version in item["tags"]]
    return len(matches) == 1 and "latest" in matches[0]["tags"]


def container_items(raw_items):
    items = []
    for raw in raw_items:
        if not isinstance(raw, dict):
            raise ValueError("image version was not an object")
        tags = ((raw.get("metadata") or {}).get("container") or {}).get("tags") or []
        if not isinstance(tags, list):
            raise ValueError("container tags were not a list")
        if "id" not in raw or "created_at" not in raw:
            raise ValueError("image version is missing an id or timestamp")
        items.append(
            {
                "id": raw["id"],
                "created_at": raw["created_at"],
                "tags": [str(tag) for tag in tags],
            }
        )
    return items


def release_items(raw_items):
    items = []
    for raw in raw_items:
        if not isinstance(raw, dict):
            raise ValueError("release was not an object")
        tag = raw.get("tag_name")
        created = raw.get("published_at") or raw.get("created_at")
        if not tag or not created:
            raise ValueError("a release is missing a tag or timestamp")
        # client-v* releases belong to the TypeScript client workflow.
        if str(tag).startswith("client-v"):
            continue
        items.append({"id": tag, "created_at": created})
    return items


def fetch_pages(path):
    payload = json.loads(run_gh(["api", "--paginate", "--slurp", path]))
    return flatten_pages(payload)


def flatten_pages(payload):
    if not isinstance(payload, list):
        raise ValueError("expected a JSON array")
    if not payload:
        return []
    if all(isinstance(page, list) for page in payload):
        flat = []
        for page in payload:
            for item in page:
                flat.append(item)
        return flat
    if all(isinstance(page, dict) for page in payload):
        return payload
    raise ValueError("expected a list of published items")


def load_with_retry(load, ready):
    attempts = int(os.environ.get("CLEANUP_ATTEMPTS", "5"))
    pause = float(os.environ.get("CLEANUP_PAUSE_SECONDS", "2"))
    if attempts < 1:
        attempts = 1
    items = []
    for attempt in range(1, attempts + 1):
        items = load()
        if ready(items):
            return items
        if attempt < attempts and pause > 0:
            time.sleep(pause)
    return items


def current_publish_version():
    script = Path(__file__).resolve().parent / "publish-version.sh"
    proc = subprocess.run(["sh", str(script)], check=False, capture_output=True, text=True)
    if proc.returncode != 0:
        sys.stderr.write(proc.stderr)
        return None
    version = proc.stdout.strip()
    if not PUBLISH_VERSION_RE.fullmatch(version):
        sys.stderr.write(f"cleanup: refusing version {version}\n")
        return None
    return version


def require_token():
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if not token:
        sys.stderr.write("cleanup: set GH_TOKEN or GITHUB_TOKEN. The token is not printed.\n")
        return None
    os.environ["GH_TOKEN"] = token
    if not os.environ.get("GITHUB_TOKEN"):
        os.environ["GITHUB_TOKEN"] = token
    return token


def run_gh(args):
    proc = subprocess.run(["gh", *args], check=False, capture_output=True, text=True)
    if proc.returncode != 0:
        sys.stderr.write(scrub(proc.stderr))
        if proc.stdout:
            sys.stderr.write(scrub(proc.stdout))
        raise SystemExit(proc.returncode or 1)
    return proc.stdout


def scrub(text):
    for name in ("GH_TOKEN", "GITHUB_TOKEN"):
        secret = os.environ.get(name) or ""
        if len(secret) >= 8:
            text = text.replace(secret, "[token]")
    return text


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
