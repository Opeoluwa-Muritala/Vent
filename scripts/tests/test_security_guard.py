import importlib.util
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("security_guard", ROOT / "scripts/security_guard.py")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class SecurityGuardTests(unittest.TestCase):
    def setUp(self):
        rules = json.loads((ROOT / "config/security-rules.json").read_text(encoding="utf-8"))
        self.guard = MODULE.SecurityGuard(ROOT, rules)

    def identifiers(self, path, content, mode="100644"):
        return {finding[2] for finding in self.guard.inspect(path, content, mode)}

    def test_editor_configuration_is_allowed_without_deleting_it(self):
        self.assertEqual(set(), self.identifiers(".editorconfig", b"root = true\n"))

    def test_executable_payload_is_blocked_even_when_renamed_as_an_image(self):
        self.assertIn("EXECUTABLE_PAYLOAD", self.identifiers("assets/photo.jpg", b"MZpayload"))

    def test_hidden_paths_and_symlinks_require_review(self):
        self.assertIn("HIDDEN_PATH", self.identifiers(".cache/payload.py", b"print(1)"))
        self.assertIn("INDIRECT_FILE", self.identifiers("assets/link", b"../../elsewhere", "120000"))

    def test_dynamic_and_obfuscated_javascript_are_blocked(self):
        self.assertIn("JS_DYNAMIC_EXECUTION", self.identifiers("app.js", b"eval" + b"(input)"))
        self.assertIn("JS_OBFUSCATION", self.identifiers("app.js", b"const _0x" + b"abcd = 1;"))

    def test_encoded_powershell_and_remote_shell_pipes_are_blocked(self):
        self.assertIn("ENCODED_SHELL", self.identifiers("run.ps1", b"powershell " + b"-EncodedCommand AAAA"))
        self.assertIn("REMOTE_SHELL_PIPE", self.identifiers("run.sh", b"curl https://example.com/script " + b"| sh"))

    def test_secret_values_are_not_in_diagnostic_messages(self):
        secret = b"AK" + b"IA" + b"A" * 16
        findings = self.guard.inspect("settings.py", secret)
        self.assertIn("ACCESS_TOKEN", {finding[2] for finding in findings})
        self.assertNotIn(secret.decode(), str(findings))

    def test_protected_policy_changes_fail_closed(self):
        self.guard.manifest = {"config/security-rules.json": MODULE.digest(b"reviewed")}
        self.assertIn("GUARD_POLICY_CHANGED", self.identifiers("config/security-rules.json", b"changed"))

    def test_pinned_vendor_changes_are_not_silently_exempt(self):
        self.assertIn("ARTIFACT_CHANGED", self.identifiers(
            "frontend/composeApp/src/wasmJsMain/resources/vendor/jsqr.js", b"changed"))

    def test_active_svg_and_non_utf8_source_are_blocked(self):
        self.assertIn("ACTIVE_SVG", self.identifiers("icon.svg", b"<svg onload='x()'/>"))
        self.assertIn("SOURCE_ENCODING", self.identifiers("app.py", b"\xff\xfe"))


if __name__ == "__main__":
    unittest.main()
