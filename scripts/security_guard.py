import argparse
import fnmatch
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path, PurePosixPath


def digest(data):
    return hashlib.sha256(data.replace(b"\r\n", b"\n")).hexdigest()


class SecurityGuard:
    def __init__(self, repository, rules, manifest=None):
        self.repository = Path(repository).resolve()
        self.rules = rules
        self.manifest = manifest
        self.patterns = [(entry, re.compile(entry["pattern"], re.I | re.M)) for entry in rules["rules"]]
        self.scanned = set()

    def git(self, *arguments):
        result = subprocess.run(
            ["git", "--no-pager", "-C", str(self.repository), *arguments],
            stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30, check=False,
        )
        if result.returncode:
            raise ValueError("Git inspection failed; fetch the referenced commits and retry.")
        return result.stdout

    def revision(self, value):
        if not value or value.startswith("-") or any(character.isspace() for character in value):
            raise ValueError("Invalid revision.")
        resolved = self.git("rev-parse", "--verify", value + "^{commit}").decode().strip()
        if not re.fullmatch(r"[0-9a-f]{40,64}", resolved):
            raise ValueError("Invalid commit object.")
        return resolved

    def inspect(self, path, data, mode="100644"):
        issues = []
        location = PurePosixPath(path)
        names = location.parts
        if location.is_absolute() or ".." in names or any(ord(character) < 32 for character in path):
            return [(path, 0, "UNSAFE_PATH", "Unsafe repository path.")]
        if any(name in self.rules["blocked_segments"] for name in names):
            issues.append((path, 0, "BLOCKED_PATH", "Local dependency or credential directory is blocked."))
        if any(name.startswith(".") and name not in self.rules["allowed_hidden_names"] for name in names):
            issues.append((path, 0, "HIDDEN_PATH", "Unapproved hidden path requires review."))
        if location.name == ".env" or location.suffix.lower() in self.rules["blocked_suffixes"]:
            issues.append((path, 0, "SENSITIVE_FILE", "Executable, credential or generated package is blocked."))
        if mode in {"120000", "160000"}:
            issues.append((path, 0, "INDIRECT_FILE", "Symlinks and submodules require explicit review."))
        if self.manifest is not None and any(fnmatch.fnmatchcase(path, pattern) for pattern in self.rules["protected_paths"]):
            if self.manifest.get(path) != digest(data):
                issues.append((path, 0, "GUARD_POLICY_CHANGED", "Review this security control and reinstall the trusted guard."))
        approved = self.rules["approved_artifacts"].get(path)
        if approved is not None:
            if hashlib.sha256(data).hexdigest() != approved:
                issues.append((path, 0, "ARTIFACT_CHANGED", "Pinned artifact checksum changed; review is required."))
            return issues
        if data.startswith((b"MZ", b"\x7fELF", b"\xcf\xfa\xed\xfe", b"\xfe\xed\xfa\xcf", b"\xca\xfe\xba\xbe")):
            issues.append((path, 0, "EXECUTABLE_PAYLOAD", "Native executable payload is blocked regardless of filename."))
        if not any(fnmatch.fnmatchcase(path, pattern) for pattern in self.rules["text_globs"]):
            return issues
        if len(data) > self.rules["max_text_bytes"]:
            return issues + [(path, 0, "OVERSIZE_SOURCE", "Source exceeds the review limit; it was not silently skipped.")]
        try:
            text = data.decode("utf-8-sig")
        except UnicodeDecodeError:
            return issues + [(path, 0, "SOURCE_ENCODING", "Source must use inspectable UTF-8 encoding.")]
        if any(character in text for character in "\u202a\u202b\u202d\u202e\u2066\u2067\u2068\u2069"):
            issues.append((path, 0, "BIDI_CONTROL", "Hidden bidirectional source controls are blocked."))
        for entry, expression in self.patterns:
            if any(fnmatch.fnmatchcase(path, pattern) for pattern in entry["files"]):
                match = expression.search(text)
                if match:
                    issues.append((path, text.count("\n", 0, match.start()) + 1, entry["id"], entry["message"]))
        return issues

    def blob(self, object_id):
        process = subprocess.Popen(
            ["git", "--no-pager", "-C", str(self.repository), "cat-file", "blob", object_id],
            stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
        )
        try:
            data = process.stdout.read(self.rules["max_text_bytes"] + 1)
            if len(data) > self.rules["max_text_bytes"]:
                process.kill()
            process.wait(timeout=30)
            if process.returncode and len(data) <= self.rules["max_text_bytes"]:
                raise ValueError("Could not inspect a repository blob.")
            return data
        finally:
            if process.poll() is None:
                process.kill()
                process.wait(timeout=5)
            process.stdout.close()

    def scan_tree(self, revision, paths=None, staged=False):
        raw = self.git("ls-files", "--stage", "-z") if staged else self.git("ls-tree", "-r", "-z", revision)
        issues = []
        for record in raw.split(b"\0"):
            if not record:
                continue
            metadata, raw_path = record.split(b"\t", 1)
            fields = metadata.decode("ascii").split()
            path = raw_path.decode("utf-8", "strict")
            if staged and fields[2] != "0":
                raise ValueError("Resolve all merge conflicts before scanning the staged tree.")
            if paths is not None and path not in paths:
                continue
            mode, object_id = (fields[0], fields[1]) if staged else (fields[0], fields[2])
            key = (path, object_id, mode)
            if key not in self.scanned:
                self.scanned.add(key)
                issues.extend(self.inspect(path, self.blob(object_id), mode))
        return issues

    def scan_staged(self):
        names = self.git("diff", "--cached", "--name-only", "--diff-filter=ACMR", "-z")
        paths = {path.decode("utf-8") for path in names.split(b"\0") if path}
        return self.scan_tree("", paths, staged=True)

    def scan_range(self, base, head):
        head = self.revision(head)
        if not base or set(base) == {"0"}:
            return self.scan_tree(head)
        base = self.revision(base)
        commits = self.git("rev-list", "--reverse", base + ".." + head).decode().splitlines()
        if len(commits) > self.rules["max_commits"]:
            raise ValueError("Commit range exceeds the review limit.")
        issues = []
        for commit in commits:
            changed = self.git("diff-tree", "-m", "--root", "-r", "--no-commit-id", "--name-only", "--diff-filter=ACMR", "-z", commit)
            paths = {path.decode("utf-8") for path in changed.split(b"\0") if path}
            issues.extend(self.scan_tree(commit, paths))
        return issues


def main():
    parser = argparse.ArgumentParser(description="Read-only repository malware/injection guard.")
    parser.add_argument("--repository", default=".")
    parser.add_argument("--rules", type=Path, default=Path(__file__).resolve().parents[1] / "config/security-rules.json")
    parser.add_argument("--manifest", type=Path)
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--staged", action="store_true")
    modes.add_argument("--revision")
    modes.add_argument("--range", nargs=2, metavar=("BASE", "HEAD"))
    modes.add_argument("--pre-push", action="store_true")
    arguments = parser.parse_args()
    try:
        rules = json.loads(arguments.rules.read_text(encoding="utf-8"))
        if rules.get("version") != 1:
            raise ValueError("Unsupported guard ruleset.")
        manifest = json.loads(arguments.manifest.read_text(encoding="utf-8")) if arguments.manifest else None
        guard = SecurityGuard(arguments.repository, rules, manifest)
        if arguments.staged:
            issues = guard.scan_staged()
        elif arguments.revision:
            issues = guard.scan_tree(guard.revision(arguments.revision))
        elif arguments.range:
            issues = guard.scan_range(*arguments.range)
        else:
            issues = []
            for line in sys.stdin:
                parts = line.split()
                if len(parts) != 4:
                    raise ValueError("Malformed push ref input.")
                if set(parts[1]) != {"0"}:
                    issues.extend(guard.scan_range(parts[3], parts[1]))
        for path, number, rule, message in sorted(set(issues)):
            print(f"{path}:{number}: [{rule}] {message}", file=sys.stderr)
        if issues:
            print("Security guard blocked this operation. No files were deleted or executed.", file=sys.stderr)
            return 1
        print(f"Security guard passed ({len(guard.scanned)} inspected blobs).")
        return 0
    except (OSError, ValueError, KeyError, re.error, subprocess.SubprocessError) as error:
        print(f"Security guard could not complete: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
