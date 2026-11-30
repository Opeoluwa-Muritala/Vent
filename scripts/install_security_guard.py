import argparse
import fnmatch
import hashlib
import json
import shlex
import subprocess
import sys
from pathlib import Path


def git(repository, *arguments, required=True):
    result = subprocess.run(
        ["git", "-C", str(repository), *arguments],
        stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30, check=False,
    )
    if required and result.returncode:
        raise RuntimeError("Git configuration failed.")
    return result.stdout.decode("utf-8").strip()


def install():
    repository = Path(git(Path.cwd(), "rev-parse", "--show-toplevel")).resolve()
    git_directory = Path(git(repository, "rev-parse", "--absolute-git-dir")).resolve()
    destination = git_directory / "security-guard"
    if destination.is_symlink() or not destination.resolve().is_relative_to(git_directory):
        raise RuntimeError("Unsafe guard installation path.")
    destination.mkdir(exist_ok=True)
    policy_path = repository / "config/security-rules.json"
    rules = json.loads(policy_path.read_text(encoding="utf-8"))
    manifest = {}
    for pattern in rules["protected_paths"]:
        for source in repository.glob(pattern):
            if source.is_symlink() or not source.resolve().is_relative_to(repository):
                raise RuntimeError("Security controls cannot be symlinks.")
            if source.is_file():
                manifest[source.relative_to(repository).as_posix()] = hashlib.sha256(
                    source.read_bytes().replace(b"\r\n", b"\n")
                ).hexdigest()
    files = {
        "security_guard.py": (repository / "scripts/security_guard.py").read_bytes(),
        "rules.json": policy_path.read_bytes(),
        "manifest.json": json.dumps(manifest, indent=2).encode("utf-8"),
    }
    for name, data in files.items():
        target = destination / name
        if target.is_symlink():
            raise RuntimeError("Unsafe guard file destination.")
        target.write_bytes(data)
    command = [
        sys.executable, str(destination / "security_guard.py"),
        "--repository", str(repository), "--rules", str(destination / "rules.json"),
        "--manifest", str(destination / "manifest.json"), "--staged",
    ]
    subprocess.run(command, check=True, timeout=120)
    previous = git(repository, "config", "--get", "securityGuard.previousHooksPath", required=False)
    if not previous:
        previous = git(repository, "config", "--get", "core.hooksPath", required=False)
        if previous:
            git(repository, "config", "--local", "securityGuard.previousHooksPath", previous)
    hooks = destination / "hooks"
    if hooks.is_symlink():
        raise RuntimeError("Unsafe hooks directory.")
    hooks.mkdir(exist_ok=True)
    quoted = " ".join(shlex.quote(Path(argument).as_posix()) if index in {0, 1, 3, 5, 7} else shlex.quote(argument)
                      for index, argument in enumerate(command[:-1]))
    modes = {"pre-commit": "--staged", "pre-push": "--pre-push",
             "post-merge": "--revision HEAD", "post-checkout": "--revision HEAD", "post-rewrite": "--revision HEAD"}
    for name, mode in modes.items():
        target = hooks / name
        if target.is_symlink():
            raise RuntimeError("Unsafe hook file.")
        target.write_text("#!/bin/sh\nexec " + quoted + " " + mode + "\n", encoding="utf-8", newline="\n")
        target.chmod(0o755)
    git(repository, "config", "--local", "core.hooksPath", hooks.as_posix())
    print("Installed reviewed, read-only guard in " + str(destination))
    print("Previous global hooks are unchanged. Security-control changes require review and reinstallation.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Install reviewed guard copies outside the tracked worktree.")
    parser.add_argument("--install", action="store_true", required=True)
    parser.parse_args()
    install()
