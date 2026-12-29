"""OpenHealth imaging library boundary. Managed by openhealth-dev-rules."""
from pathlib import Path
import re
import sys


def check(root):
    src = root / "src"
    errors = []
    if not (src / "lib.rs").is_file():
        errors.append("Missing Rust library")
    for file in src.rglob("*.rs"):
        parts = file.relative_to(src).parts
        if parts[0] in ("ffi.rs", "ffi", "wasm.rs", "wasm"):
            continue
        code = file.read_text()
        if re.search(r"\b(?:crate|super)::ffi\b", code):
            errors.append(f"{file.relative_to(root)} depends on the FFI adapter")
    return errors


if __name__ == "__main__":
    problems = check(Path(__file__).resolve().parents[1])
    print("\n".join(problems) or "Imaging boundaries OK")
    sys.exit(bool(problems))
