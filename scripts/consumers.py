"""Distribute and verify the API and client checks without requiring a remote."""
import argparse
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
CLIENTS = {
    "openhealth-web": "web",
    "openhealth-macos-app": "swift",
    "openhealth-macos-emr": "swift",
    "openhealth-swift-imaging-viewer": "swift",
    "openhealth-lib-imaging": "rust",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--workspace", type=Path, default=ROOT.parent)
    args = parser.parse_args()
    targets = {name: (f"clients/{lang}.py", "scripts/check-architecture.py")
               for name, lang in CLIENTS.items()}
    server = "gradle/openhealth-server.gradle.kts"
    targets["openhealth-app-api"] = (server, server)
    errors = []
    entries = list(targets.items()) + [
        ("openhealth-app-api", ("gradle/server.versions.toml", "gradle/libs.versions.toml")),
        ("openhealth-app-saga-api", ("gradle/openhealth-saga.gradle.kts", "gradle/openhealth-saga.gradle.kts")),
        ("openhealth-app-saga-api", ("gradle/server.versions.toml", "gradle/libs.versions.toml"))
    ]
    for name, (template, target) in entries:
        project = args.workspace / name
        path = project / target
        if not project.is_dir() or path.is_symlink() or not path.resolve().is_relative_to(project.resolve()):
            errors.append(name + " missing or unsafe path")
            continue
        content = (ROOT / template).read_text()
        before = path.read_text() if path.exists() else ""
        if before != content:
            if not args.apply or (before and "Managed by openhealth-dev-rules" not in before):
                errors.append(name + " unmanaged or outdated check")
                continue
            path.parent.mkdir(exist_ok=True)
            path.write_text(content)
        if name in CLIENTS and subprocess.call([sys.executable, str(path)]) != 0:
            errors.append(name + " failed")
    print("\n".join(errors) or "All client checks and server convention files match")
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
