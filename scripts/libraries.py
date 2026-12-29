"""Check or synchronize standalone library convention files without fetching anything."""
import argparse
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
NAMES = (ROOT / "libraries.txt").read_text().splitlines()
FILES = ("gradle/libs.versions.toml", "gradle/openhealth-library.gradle.kts")
APPLY = 'apply(from = "gradle/openhealth-library.gradle.kts")'


def migrate(source, child=False):
    text = source.replace("jvmToolchain(25)", "jvmToolchain(libs.versions.jdk.get().toInt())")
    text = text.replace('testImplementation("io.kotest:kotest-runner-junit5:6.3.0")\n'
                        '    testImplementation("io.kotest:kotest-assertions-core:6.3.0")',
                        'testImplementation(libs.bundles.kotest)')
    if child:
        return text.replace('group = "us.myong.openhealth"\nversion = "0.1.0-SNAPSHOT"',
                            'group = rootProject.group\nversion = rootProject.version')
    text = text.replace('version "2.5.0"', 'version libs.versions.kotlin.get()')
    text = text.replace('kotlin("jvm") version libs.versions.kotlin.get()', 'alias(libs.plugins.kotlin.jvm)')
    text = text.replace('id("org.jlleitschuh.gradle.ktlint") version "15.0.1"', 'alias(libs.plugins.ktlint)')
    text = text.replace('group = "us.myong.openhealth"\nversion = "0.1.0-SNAPSHOT"', APPLY)
    text = text.replace('tasks.test {\n    useJUnitPlatform()\n}\n', '')
    text = text.replace(':0.1.0-SNAPSHOT"', ':${project.version}"')
    text = re.sub(r'\n{3,}', '\n\n', text).rstrip() + '\n'
    for token in (APPLY, "alias(libs.plugins.kotlin.jvm)", "alias(libs.plugins.ktlint)",
                  "libs.bundles.kotest", "libs.versions.jdk", "explicitApi()"):
        if token not in text:
            raise ValueError("unrecognized build, missing " + token)
    return text


def expected(project):
    if not (project / "settings.gradle.kts").is_file():
        raise ValueError("missing checkout")
    for name in FILES:
        yield project / name, (ROOT / name).read_text()
    build = project / "build.gradle.kts"
    yield build, migrate(build.read_text())
    children = {"openhealth-domain": "adapter-jpa", "openhealth-infrastructure-hira": "client",
                "openhealth-infrastructure-redconnect": "cli"}
    if project.name in children:
        child = project / children[project.name] / "build.gradle.kts"
        yield child, migrate(child.read_text(), child=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--workspace", type=Path, default=ROOT.parent)
    parser.add_argument("names", nargs="*")
    args = parser.parse_args()
    names = args.names or NAMES
    updates = []
    for name in names:
        if name not in NAMES:
            parser.error("unregistered project " + name)
        project = args.workspace / name
        for path, content in expected(project):
            if path.is_symlink() or not path.resolve().is_relative_to(project.resolve()):
                parser.error("unsafe destination " + str(path))
            before = path.read_text() if path.exists() else None
            if before != content:
                if before and path.name in ("libs.versions.toml", "openhealth-library.gradle.kts") and 'Managed by openhealth-dev-rules' not in before:
                    parser.error("unmanaged file " + str(path))
                updates.append((path, content))
    for path, content in updates:
        print(path.relative_to(args.workspace))
        if args.apply:
            path.parent.mkdir(exist_ok=True)
            path.write_text(content)
    print(f"{len(names)} libraries, {len(updates)} differences")
    return int(bool(updates) and not args.apply)


if __name__ == "__main__":
    sys.exit(main())
