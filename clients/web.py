"""OpenHealth web transport boundary. Managed by openhealth-dev-rules."""
from pathlib import Path
import re
import sys


def check(root):
    src = root / "src"
    errors = []
    for name in ("emr/clinicRpc.ts", "emr/clinic_pb.ts"):
        if not (src / name).is_file():
            errors.append("Missing " + name)
    for file in src.rglob("*.ts*"):
        if file.suffix not in (".ts", ".tsx"):
            continue
        name = file.relative_to(src).as_posix()
        code = file.read_text()
        if name != "emr/clinicRpc.ts" and re.search(r"""['"]@connectrpc/connect-web['"]""", code):
            errors.append(f"{name} bypasses the EMR transport")
        if not name.startswith("emr/") and re.search(r"""['"][^'"]*clinic_pb(?:\.js)?['"]""", code):
            errors.append(f"{name} imports clinic messages outside EMR")
    return errors


if __name__ == "__main__":
    problems = check(Path(__file__).resolve().parents[1])
    print("\n".join(problems) or "Web boundaries OK")
    sys.exit(bool(problems))
