"""OpenHealth Swift module boundaries. Managed by openhealth-dev-rules."""
from pathlib import Path
import re
import sys


def check(root):
    sources = root / "Sources"
    errors = []
    protected = {"FHIRKit", "ChartKit", "ViewerKit"}
    modules = {p.name for p in sources.iterdir() if p.is_dir()}
    if not modules & protected:
        errors.append("Missing library target")
    for module in modules & protected:
        forbidden = (modules - protected) | {"SwiftUI"}
        if module == "FHIRKit":
            forbidden |= {"AppKit", "UIKit", "ChartKit", "ViewerKit", "SwiftProtobuf"}
        if module == "ViewerKit":
            forbidden |= {"AppKit", "UIKit", "ChartKit", "FHIRKit"}
        for file in (sources / module).rglob("*.swift"):
            imports = set(re.findall(r"(?m)^\s*(?:@\w+\s+|public\s+)?import\s+(\w+)", file.read_text()))
            for target in sorted(imports & forbidden):
                errors.append(f"{file.relative_to(root)} imports {target}")
    return errors


if __name__ == "__main__":
    problems = check(Path(__file__).resolve().parents[1])
    print("\n".join(problems) or "Swift boundaries OK")
    sys.exit(bool(problems))
